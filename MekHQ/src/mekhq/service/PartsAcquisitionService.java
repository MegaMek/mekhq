/*
 * Copyright (C) 2017-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import mekhq.campaign.Campaign;
import mekhq.campaign.finances.Money;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PartInventory;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.IAcquisitionWork;

public class PartsAcquisitionService {
    private static Map<String, List<IAcquisitionWork>> acquisitionMap = null;
    private static Map<String, PartCountInfo> partCountInfoMap = new HashMap<>();

    private static int inTransitCount = 0;
    private static int onOrderCount = 0;
    private static int omniPodCount = 0;
    private static int missingCount = 0;
    private static int requiredCount = 0;
    private static int unavailableCount = 0;
    private static Money missingTotalPrice = Money.zero();

    private PartsAcquisitionService() {
    }

    public static Map<String, List<IAcquisitionWork>> getAcquisitionMap() {
        return acquisitionMap;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setAcquisitionMap(Map<String, List<IAcquisitionWork>> acquisitionMap) {
        PartsAcquisitionService.acquisitionMap = acquisitionMap;
    }

    public static Map<String, PartCountInfo> getPartCountInfoMap() {
        return partCountInfoMap;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setPartCountInfoMap(Map<String, PartCountInfo> partCountInfoMap) {
        PartsAcquisitionService.partCountInfoMap = partCountInfoMap;
    }

    public static int getInTransitCount() {
        return inTransitCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setInTransitCount(int inTransitCount) {
        PartsAcquisitionService.inTransitCount = inTransitCount;
    }

    public static int getOnOrderCount() {
        return onOrderCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setOnOrderCount(int onOrderCount) {
        PartsAcquisitionService.onOrderCount = onOrderCount;
    }

    public static int getOmniPodCount() {
        return omniPodCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setOmniPodCount(int omniPodCount) {
        PartsAcquisitionService.omniPodCount = omniPodCount;
    }

    public static int getMissingCount() {
        return missingCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setMissingCount(int missingCount) {
        PartsAcquisitionService.missingCount = missingCount;
    }

    public static int getRequiredCount() {
        return requiredCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setRequiredCount(int requiredCount) {
        PartsAcquisitionService.requiredCount = requiredCount;
    }

    public static int getUnavailableCount() {
        return unavailableCount;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setUnavailableCount(int unavailableCount) {
        PartsAcquisitionService.unavailableCount = unavailableCount;
    }

    public static Money getMissingTotalPrice() {
        return missingTotalPrice;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public static void setMissingTotalPrice(Money missingTotalPrice) {
        PartsAcquisitionService.missingTotalPrice = missingTotalPrice;
    }

    public static void buildPartsList(Campaign campaign) {
        acquisitionMap = new HashMap<>();

        for (Unit unit : campaign.getServiceableUnits()) {
            for (IAcquisitionWork aw : unit.getPartsNeeded()) {
                if (null == aw.getAcquisitionPart()) {
                    continue;
                }

                List<IAcquisitionWork> awList = acquisitionMap.computeIfAbsent(aw.getAcquisitionDisplayName(),
                      k -> new ArrayList<>());

                awList.add(aw);
            }
        }

        generateSummaryCounts(campaign);
    }

    /**
     * Counts the spares of a part that sit in OmniPods, ready to be pulled out for a repair.
     *
     * <p>Only parts that can be podded and have an empty-slot counterpart are counted. Armor and ammunition
     * spares match each other whether or not they are flagged as podded, so counting them would report all
     * ordinary spare stock as pod stock and offer a "Remove One From Pod" action that cannot work.</p>
     *
     * @param campaign the campaign whose warehouse is searched
     * @param part     the part needed for the repair
     *
     * @return the number of podded spares, or {@code 0} when the part cannot be held in a pod
     */
    static int countPoddedSpares(Campaign campaign, Part part) {
        boolean isAlreadyPodded = part.isOmniPodded();
        boolean canBeHeldInPod = part.isOmniPoddable() && (part.getMissingPart() != null);
        if (isAlreadyPodded || !canBeHeldInPod) {
            return 0;
        }

        part.setOmniPodded(true);
        try {
            return Math.max(0, campaign.getPartInventory(part).getSupply());
        } finally {
            part.setOmniPodded(false);
        }
    }

    /**
     * Counts the spares on their way for a part a unit needs.
     *
     * <p>A missing part counts its own replacements, the same count the repair bay shows, because it can accept
     * spares the usual same-part check misses. A bought battle armor suit gets its weapons and armor attached and is
     * priced from them, so it never matched the bare suit being shopped for, and the dialog showed none in transit
     * and asked for the suit again.</p>
     *
     * @param work      the part a unit needs
     * @param inventory the campaign's count of spares matching the part being shopped for
     *
     * @return how many spares that can fill the need are on their way
     */
    static int countInTransit(IAcquisitionWork work, PartInventory inventory) {
        if (work instanceof MissingPart missingPart) {
            return missingPart.getReplacementInventory().getTransit();
        }
        return inventory.getTransit();
    }

    public static void generateSummaryCounts(Campaign campaign) {
        partCountInfoMap = new HashMap<>();

        Person admin = campaign.getPlayerForce().getHumanResources()
                             .getLogisticsPerson(campaign.getCampaignOptions(),
                                   campaign.getPlayerForce().isClanForce(),
                                   campaign.getLocalDate());

        for (List<IAcquisitionWork> awList : acquisitionMap.values()) {
            IAcquisitionWork awFirst = awList.getFirst();
            Part part = awFirst.getAcquisitionPart();
            PartCountInfo pci = new PartCountInfo();

            PartInventory inventories = campaign.getPartInventory(part);
            pci.setCountModifier(inventories.getCountModifier());

            int inTransit = countInTransit(awFirst, inventories);
            int onOrder = inventories.getOrdered();
            int omniPod = countPoddedSpares(campaign, part);

            int missing = Math.max(0, awList.size() - inTransit - onOrder);

            pci.setKey(awFirst.getAcquisitionDisplayName());
            pci.setRequiredCount(awList.size());
            pci.setStickerPrice(part.getStickerPrice());
            pci.setMissingCount(missing);
            pci.setOmniPodCount(omniPod);
            pci.setInTransitCount(inTransit);
            pci.setOnOrderCount(onOrder);

            SkillCheck skillCheck = campaign.checkAcquisition(awFirst, admin, true);
            if (skillCheck.getTargetNumber().isImpossible()) {
                pci.setCanBeAcquired(false);
                pci.setFailedMessage(skillCheck.getTargetNumber().getPlainDesc());
            }

            partCountInfoMap.put(awList.getFirst().getAcquisitionDisplayName(), pci);
        }

        inTransitCount = 0;
        onOrderCount = 0;
        omniPodCount = 0;
        missingCount = 0;
        requiredCount = 0;
        unavailableCount = 0;
        missingTotalPrice = Money.zero();

        // campaign.addReport("***START: generateSummaryCounts");

        for (PartCountInfo pci : partCountInfoMap.values()) {
            inTransitCount += pci.getInTransitCount();
            onOrderCount += pci.getOnOrderCount();
            missingCount += pci.getMissingCount();
            requiredCount += pci.getRequiredCount();
            omniPodCount += pci.getOmniPodCount();

            if (pci.getMissingCount() > 0) {
                if (!pci.isCanBeAcquired()) {
                    unavailableCount += pci.getMissingCount();
                } else {
                    missingTotalPrice = missingTotalPrice.plus(
                          pci.getStickerPrice().multipliedBy(pci.getMissingCount()));
                }
            }

            // campaign.addReport(pci.toString());
        }

        // campaign.addReport("***END: generateSummaryCounts");
    }

    public static class PartCountInfo {
        private String key;
        private int requiredCount;
        private int missingCount;
        private int inTransitCount;
        private int onOrderCount;
        private String countModifier = "";
        private int omniPodCount;
        private Money stickerPrice;
        private String failedMessage;
        private boolean canBeAcquired = true;

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public int getRequiredCount() {
            return requiredCount;
        }

        public void setRequiredCount(int requiredCount) {
            this.requiredCount = requiredCount;
        }

        public int getMissingCount() {
            return missingCount;
        }

        public void setMissingCount(int missingCount) {
            this.missingCount = missingCount;
        }

        public int getInTransitCount() {
            return inTransitCount;
        }

        public void setInTransitCount(int inTransitCount) {
            this.inTransitCount = inTransitCount;
        }

        public int getOnOrderCount() {
            return onOrderCount;
        }

        public void setOnOrderCount(int onOrderCount) {
            this.onOrderCount = onOrderCount;
        }

        public int getOmniPodCount() {
            return omniPodCount;
        }

        public void setOmniPodCount(int omniPodCount) {
            this.omniPodCount = omniPodCount;
        }

        public String getCountModifier() {
            return countModifier;
        }

        public void setCountModifier(String countModifier) {
            this.countModifier = countModifier;
        }

        public Money getStickerPrice() {
            return stickerPrice;
        }

        public void setStickerPrice(Money stickerPrice) {
            this.stickerPrice = stickerPrice;
        }

        public String getFailedMessage() {
            return failedMessage;
        }

        public void setFailedMessage(String failedMessage) {
            this.failedMessage = failedMessage;
        }

        public boolean isCanBeAcquired() {
            return canBeAcquired;
        }

        public void setCanBeAcquired(boolean canBeAcquired) {
            this.canBeAcquired = canBeAcquired;
        }

        @Override
        public String toString() {
            return key + "{"
                         + "requiredCount=" + requiredCount
                         + ",missingCount=" + missingCount
                         + ",inTransitCount=" + inTransitCount
                         + ",onOrderCount=" + onOrderCount
                         + ",omniPodCount=" + omniPodCount
                         + ",countModifier='" + countModifier + "'"
                         + ",stickerPrice=" + stickerPrice
                         + ",failedMessage='" + failedMessage + "'"
                         + ",canBeAcquired=" + canBeAcquired
                         + "}";
        }
    }
}
