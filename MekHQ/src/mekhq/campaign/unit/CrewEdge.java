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
package mekhq.campaign.unit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import jakarta.annotation.Nullable;
import megamek.common.options.OptionsConstants;
import megamek.common.units.Crew;
import megamek.common.units.Entity;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Person;

/** A launch-time snapshot. MegaMek returns one Edge balance, not a transaction history or per-seat balances. */
public record CrewEdge(List<String> seats, int deployed, Map<UUID, Integer> contributions) {
    public static Map<UUID, CrewEdge> capture(List<Unit> units, CampaignOptions options) {
        if (!options.get(CampaignOption.USE_EDGE)) {
            return Map.of();
        }

        Map<UUID, CrewEdge> pools = new HashMap<>();
        for (Unit unit : units) {
            Crew crew = unit.getEntity().getCrew();
            int deployed = balance(crew);
            if (deployed <= 0) {
                continue;
            }
            boolean commandersOnly = unit.isOnlyCommandersMatter(options);
            List<Person> contributors = unit.getEdgeContributors(commandersOnly);
            boolean individual = commandersOnly || (unit.usesSoloPilot() && contributors.size() == 1);
            Map<UUID, Integer> contributions = new HashMap<>();
            for (Person person : contributors) {
                // Individual pools pay the exact difference, even if the campaign balance has since changed.
                contributions.put(person.getId(), individual ? deployed : person.getCurrentEdge());
            }
            List<String> seats = seatIds(crew);
            if (contributions.keySet().stream().anyMatch(id -> seats.contains(id.toString()))) {
                pools.put(unit.getId(), new CrewEdge(seats, deployed, Map.copyOf(contributions)));
            }
        }
        return Map.copyOf(pools);
    }

    private static List<String> seatIds(Crew crew) {
        return IntStream.range(0, crew.getSlotCount()).mapToObj(crew::getExternalIdAsString).toList();
    }

    private static int balance(@Nullable Crew crew) {
        if (crew == null || crew.getOptions() == null || crew.getOptions().getOption(OptionsConstants.EDGE) == null) {
            return -1;
        }
        return crew.getOptions().getOption(OptionsConstants.EDGE).intValue();
    }

    /** A composite crew usually has only the commander's ID; multi-seat cockpits can have a different pilot. */
    public boolean matches(@Nullable Entity entity) {
        return entity != null && entity.getCrew() != null && seats.equals(seatIds(entity.getCrew()));
    }

    public Map<UUID, Integer> spending(Crew crew) {
        int remaining = balance(crew);
        if (remaining < 0 || remaining >= deployed) {
            return Map.of();
        }
        int spent = deployed - remaining;
        // Scale by the fraction of the rounded pool spent. Round the total once, then assign leftover points
        // by largest remainder. Rounding each member separately can give the crew a different pool next battle.
        record Share(UUID id, int remainder) {}
        Map<UUID, Integer> deductions = new HashMap<>();
        List<Share> shares = new ArrayList<>();
        int remainders = 0;
        for (var contribution : contributions.entrySet()) {
            int numerator = contribution.getValue() * spent;
            int remainder = numerator % deployed;
            if (numerator >= deployed) {
                deductions.put(contribution.getKey(), numerator / deployed);
            }
            if (remainder > 0) {
                shares.add(new Share(contribution.getKey(), remainder));
                remainders += remainder;
            }
        }
        shares.sort(Comparator.comparingInt(Share::remainder).reversed().thenComparing(Share::id));
        int extra = (int) Math.round((double) remainders / deployed);
        for (int i = 0; i < extra; i++) {
            deductions.merge(shares.get(i).id(), 1, Integer::sum);
        }
        return deductions;
    }
}
