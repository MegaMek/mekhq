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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.annotation.Nullable;
import megamek.common.TargetRollModifier;
import megamek.common.enums.TechBase;
import megamek.common.rolls.TargetRoll;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.universe.Faction;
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
        return forSystem(campaign, acquisition, system, campaign.getActiveContractEnemyFactions());
    }

    private static List<TargetRollModifier> forSystem(Campaign campaign, IAcquisitionWork acquisition,
          PlanetarySystem system, Set<Faction> contractEnemyFactions) {
        return system.getPrimaryPlanet()
                     .getAcquisitionMods(campaign.getLocalDate(), campaign.getCampaignOptions(),
                           campaign.getPlayerForce().getFaction(), contractEnemyFactions, isClanItem(acquisition));
    }

    private static boolean isClanItem(IAcquisitionWork acquisition) {
        return acquisition.getTechBase() == TechBase.CLAN;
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
        return addForSearchArea(new SearchAreaCache(campaign), acquisition, check);
    }

    /**
     * As {@link #addForSearchArea(Campaign, IAcquisitionWork, SkillCheck)}, reusing the search areas already worked
     * out in {@code searchAreaCache}.
     *
     * @param searchAreaCache the search areas worked out so far
     * @param acquisition     what is being bought
     * @param check           the check to show
     *
     * @return the same check, with the best world's modifiers when they apply
     */
    public static SkillCheck addForSearchArea(SearchAreaCache searchAreaCache, IAcquisitionWork acquisition,
          SkillCheck check) {
        return check.withExternalModifiers(searchAreaCache.getModifiers(acquisition));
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
        return addForSearchArea(new SearchAreaCache(campaign), acquisition, modifiers);
    }

    /**
     * As {@link #addForSearchArea(Campaign, IAcquisitionWork, TargetRoll)}, reusing the search areas already worked
     * out in {@code searchAreaCache}.
     *
     * @param searchAreaCache the search areas worked out so far
     * @param acquisition     what is being bought
     * @param modifiers       the modifiers to show
     *
     * @return the same modifiers, with the best world's modifiers when they apply
     */
    public static TargetRoll addForSearchArea(SearchAreaCache searchAreaCache, IAcquisitionWork acquisition,
          TargetRoll modifiers) {
        if (modifiers.needsRoll()) {
            searchAreaCache.getModifiers(acquisition).forEach(modifiers::addModifier);
        }
        return modifiers;
    }

    /**
     * The best world's modifiers for each search area, worked out once and then reused. Finding the worlds in range
     * and checking each of them is slow, and a screen that shows odds for many items at once would otherwise do it
     * for every row, though most rows share the same search area.
     *
     * <p>The best world depends only on where the search starts and whether the item is Clan tech, so items that share
     * both share one entry. Entries are dropped when the campaign's day changes. They are not dropped when its
     * options or contracts change, so a screen should make a new cache whenever it refreshes.</p>
     */
    public static final class SearchAreaCache {
        private final Campaign campaign;
        private final Map<SearchAreaKey, List<TargetRollModifier>> modifiersBySearchArea = new HashMap<>();
        private LocalDate cachedDate;

        /**
         * @param campaign the campaign whose search areas are cached
         */
        public SearchAreaCache(Campaign campaign) {
            this.campaign = campaign;
            this.cachedDate = campaign.getLocalDate();
        }

        /**
         * @param acquisition what is being bought
         *
         * @return the modifiers of the best world in the daily search's range for {@code acquisition}, or none when
         *       Planetary Acquisition is not in effect or there is no system to search around
         */
        List<TargetRollModifier> getModifiers(IAcquisitionWork acquisition) {
            if (!campaign.isPlanetaryAcquisitionInEffect()) {
                return List.of();
            }
            // an order is searched for around where it is delivered: its base, or the force
            PlanetarySystem origin = campaign.getPlanetaryAcquisitionOrigin(acquisition);
            if (origin == null) {
                LOGGER.trace("[Acquisition] {}: no system to search around, so the shown odds leave out planet "
                                   + "modifiers", acquisition.getAcquisitionName());
                return List.of();
            }

            LocalDate today = campaign.getLocalDate();
            if (!today.equals(cachedDate)) {
                modifiersBySearchArea.clear();
                cachedDate = today;
            }
            return modifiersBySearchArea.computeIfAbsent(new SearchAreaKey(origin, isClanItem(acquisition)),
                  searchArea -> List.copyOf(forBestSystem(campaign, acquisition,
                        campaign.getPlanetaryAcquisitionSystems(origin))));
        }

        private record SearchAreaKey(PlanetarySystem origin, boolean isClanItem) {}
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

        Set<Faction> contractEnemyFactions = campaign.getActiveContractEnemyFactions();
        PlanetarySystem bestSystem = null;
        List<TargetRollModifier> bestModifiers = List.of();
        int bestTotal = Integer.MAX_VALUE;
        for (PlanetarySystem system : systems) {
            List<TargetRollModifier> modifiers = forSystem(campaign, acquisition, system, contractEnemyFactions);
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
                  nearestSystem, contractEnemyFactions));
            String reason = (nearestRefusal == null) ? "" : nearestRefusal.getDesc();
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getFormattedTextAt(RESOURCE_BUNDLE, "acquisition.modifier.noWorldCanSupply", maxJumps,
                        nearestSystem.getPrintableName(campaign.getLocalDate()), reason)));
        }

        String bestSystemName = bestSystem.getPrintableName(campaign.getLocalDate());
        LOGGER.trace("[Acquisition] {} tech: shown odds use {}, the best of {} systems in range",
              isClanItem(acquisition) ? "Clan" : "non-Clan", bestSystemName, systems.size());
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
