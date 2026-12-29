/*
 * Copyright (C) 2018-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.io;

import static megamek.codeUtilities.MathUtility.parseInt;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.campaign.force.CombatTeam.recalculateCombatTeams;
import static mekhq.campaign.force.Formation.FORMATION_NONE;
import static mekhq.campaign.market.personnelMarket.markets.NewPersonnelMarket.generatePersonnelMarketDataFromXML;
import static mekhq.campaign.personnel.education.EducationController.getAcademy;
import static mekhq.campaign.personnel.education.EducationController.resolveAcademySystemId;
import static mekhq.campaign.personnel.enums.PersonnelStatus.statusValidator;
import static mekhq.campaign.personnel.skills.SkillDeprecationTool.DEPRECATED_SKILLS;
import static mekhq.campaign.reputation.chaosReputation.ChaosReputation.STARTING_REPUTATION_SCORE;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;
import static org.apache.commons.lang3.ObjectUtils.firstNonNull;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.bot.princess.BehaviorSettingsFactory;
import megamek.client.generator.RandomGenderGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.client.ui.util.PlayerColour;
import megamek.common.enums.Gender;
import megamek.common.enums.TechBase;
import megamek.common.equipment.MiscType;
import megamek.common.equipment.Mounted;
import megamek.common.icons.Camouflage;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.IOption;
import megamek.common.options.OptionsConstants;
import megamek.common.units.Entity;
import megamek.common.units.EntityMovementMode;
import megamek.common.units.Jumpship;
import megamek.common.units.Mek;
import megamek.common.units.SmallCraft;
import megamek.common.units.Tank;
import megamek.common.weapons.bayWeapons.BayWeapon;
import megamek.logging.MMLogger;
import megamek.release.ReleaseChannel;
import mekhq.MHQConstants;
import mekhq.MekHQ;
import mekhq.NullEntityException;
import mekhq.campaign.*;
import mekhq.campaign.againstTheBot.AtBConfiguration;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.campaignOptions.CampaignOptionsUnmarshaller;
import mekhq.campaign.digitalGM.stratCon.StratConContractInitializer;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.force.CombatTeam;
import mekhq.campaign.force.Detachment;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.icons.UnitIcon;
import mekhq.campaign.location.AcademyCampusLocation;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.LocationNode;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.location.TransportLinksAcrossPlaces;
import mekhq.campaign.market.ForceShoppingList;
import mekhq.campaign.market.RequestedStockLevels;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.ContractMarket;
import mekhq.campaign.mission.contract.contractData.ContractHistoryData;
import mekhq.campaign.mission.contract.contractGeneration.ContractSearchType;
import mekhq.campaign.mission.contract.io.LegacyContractConverter;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.utilities.MissionCompletionManager;
import mekhq.campaign.parts.AmmoStorage;
import mekhq.campaign.parts.EnginePart;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PlainBarArmorSale;
import mekhq.campaign.parts.RefitOrderedWeightRepair;
import mekhq.campaign.parts.ReservedSpares;
import mekhq.campaign.parts.SVArmor;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.equipment.EquipmentPart;
import mekhq.campaign.parts.equipment.HeatSink;
import mekhq.campaign.parts.equipment.MASC;
import mekhq.campaign.parts.equipment.MissingAmmoBin;
import mekhq.campaign.parts.equipment.MissingEquipmentPart;
import mekhq.campaign.parts.equipment.MissingMASC;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.missing.MissingEnginePart;
import mekhq.campaign.parts.missing.MissingMekActuator;
import mekhq.campaign.parts.missing.MissingPart;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.divorce.AbstractDivorce;
import mekhq.campaign.personnel.education.Academy;
import mekhq.campaign.personnel.education.EducationController;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.education.EducationStage;
import mekhq.campaign.personnel.marriage.AbstractMarriage;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryTypes;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.AdvancedMedicalAlternateImplants;
import mekhq.campaign.personnel.procreation.AbstractProcreation;
import mekhq.campaign.personnel.ranks.RankSystem;
import mekhq.campaign.personnel.ranks.RankValidator;
import mekhq.campaign.personnel.skills.RandomSkillPreferences;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillDeprecationTool;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.TechnicianSkills;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.personnel.training.TrainingPresets;
import mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker;
import mekhq.campaign.personnel.turnoverAndRetention.RetirementDefectionTracker.LegacyRelinkResult;
import mekhq.campaign.reputation.camOpsReputation.ForceReputationController;
import mekhq.campaign.roleplay.Roleplay;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.cleanup.EquipmentUnscrambler;
import mekhq.campaign.unit.cleanup.EquipmentUnscramblerResult;
import mekhq.campaign.unit.cleanup.WithdrawnInfernoSrmAmmoCleanup;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.PlanetarySystemCampaignXmlIO;
import mekhq.campaign.universe.factionStanding.FactionStandings;
import mekhq.gui.dialog.MilestoneUpgradePathDialog;
import mekhq.io.idReferenceClasses.PersonIdReference;
import mekhq.utilities.MHQXMLUtility;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;


public record CampaignXmlParser(InputStream is, MekHQ app) {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CampaignXmlParser";
    private static final MMLogger LOGGER = MMLogger.create(CampaignXmlParser.class);

    public void close() throws IOException {
        this.is.close();
    }

    /**
     * Pulled out purely for encapsulation. Makes the code neater and easier to read.
     *
     * @param campaign   The Campaign object that is being populated.
     * @param parentNode The XML node we're working from.
     *
     */
    private static void processInfoNode(Campaign campaign, Node parentNode, Version version) throws DOMException {
        NodeList childNodes = parentNode.getChildNodes();

        // Okay, lets iterate through the children, eh?
        PlayerForce playerForce = campaign.getPlayerForce();
        for (int x = 0; x < childNodes.getLength(); x++) {
            Node childNode = childNodes.item(x);
            int nodeType = childNode.getNodeType();

            // If it's not an element, again, we're ignoring it.
            if (nodeType != Node.ELEMENT_NODE) {
                continue;
            }
            String nodeName = childNode.getNodeName();

            try {
                if (nodeName.equalsIgnoreCase("calendar")) {
                    campaign.setLocalDate(MHQXMLUtility.parseDate(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase(Camouflage.XML_TAG)) {
                    final Camouflage camouflage = Camouflage.parseFromXML(childNode);
                    playerForce.setCamouflage(camouflage);
                } else if (nodeName.equalsIgnoreCase("camoCategory")) {
                    String val = childNode.getTextContent().trim();

                    if (!val.equals("null")) {
                        campaign.getPlayerForce().getCamouflage().setCategory(val);
                    }
                } else if (nodeName.equalsIgnoreCase("camoFileName")) {
                    String val = childNode.getTextContent().trim();

                    if (!val.equals("null")) {
                        campaign.getPlayerForce().getCamouflage().setFilename(val);
                    }
                } else if (nodeName.equalsIgnoreCase("colour")) {
                    final PlayerColour colour = PlayerColour.parseFromString(childNode.getTextContent().trim());
                    playerForce.setColour(colour);
                } else if (nodeName.equalsIgnoreCase(UnitIcon.XML_TAG)) {
                    final StandardFormationIcon unitIcon = UnitIcon.parseFromXML(childNode);
                    playerForce.setUnitIcon(unitIcon);
                } else if (nodeName.equalsIgnoreCase("nameGen")) {
                    // First, get all the child nodes;
                    NodeList nl2 = childNode.getChildNodes();
                    for (int x2 = 0; x2 < nl2.getLength(); x2++) {
                        Node wn2 = nl2.item(x2);
                        if (wn2.getParentNode() != childNode) {
                            continue;
                        }
                        if (wn2.getNodeName().equalsIgnoreCase("faction")) {
                            RandomNameGenerator.getInstance().setChosenFaction(wn2.getTextContent().trim());
                        } else if (wn2.getNodeName().equalsIgnoreCase("percentFemale")) {
                            RandomGenderGenerator.setPercentFemale(parseInt(wn2.getTextContent().trim(),
                                  50));
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("dailyReportLog")) {
                    campaign.getDailyReportLog().readFromXML(childNode);
                } else if (nodeName.equalsIgnoreCase("faction")) {
                    Faction faction = Factions.getInstance().getFaction(childNode.getTextContent());
                    playerForce.setFaction(faction);
                } else if (nodeName.equalsIgnoreCase("retainerEmployerCode")) {
                    playerForce.setRetainerEmployerCode(childNode.getTextContent());
                } else if (nodeName.equalsIgnoreCase("retainerStartDate")) {
                    playerForce.setRetainerStartDate(LocalDate.parse(childNode.getTextContent()));
                } else if (nodeName.equalsIgnoreCase("crimeRating")) {
                    int crimeRating = parseInt(childNode.getTextContent());
                    playerForce.setCamOpsCrimeRating(crimeRating);
                } else if (nodeName.equalsIgnoreCase("initiativeBonus")) {
                    int bonus = parseInt(childNode.getTextContent());
                    playerForce.setInitiativeBonus(bonus);
                } else if (nodeName.equalsIgnoreCase("initiativeMaxBonus")) {
                    int bonus = parseInt(childNode.getTextContent(), 1);
                    playerForce.setInitiativeMaxBonus(bonus);
                } else if (nodeName.equalsIgnoreCase(ContractHistoryData.CONTRACTS_TAG)) {
                    ContractHistoryData.loadFromXML(childNode, campaign, version);
                } else if (nodeName.equalsIgnoreCase(ContractMarket.MARKET_TAG)) {
                    playerForce.getContractMarket().loadFromXML(childNode, campaign, version);
                } else if (nodeName.equalsIgnoreCase("crimePirateModifier")) {
                    int crimePirateModifier = parseInt(childNode.getTextContent());
                    playerForce.setCampOpsCrimePirateModifier(crimePirateModifier);
                } else if (nodeName.equalsIgnoreCase("dateOfLastCrime")) {
                    playerForce.setCampOpsDateOfLastCrime(LocalDate.parse(childNode.getTextContent()));
                } else if (nodeName.equalsIgnoreCase("reputation")) {
                    ForceReputationController reputation = new ForceReputationController().generateInstanceFromXML(
                          childNode);
                    playerForce.setCamOpsReputation(reputation);
                } else if (nodeName.equalsIgnoreCase("chaosCampaignReputation")) {
                    playerForce.setChaosCampaignReputation(parseInt(childNode.getTextContent(),
                          STARTING_REPUTATION_SCORE));
                } else if (nodeName.equalsIgnoreCase("newPersonnelMarket")) {
                    campaign.setNewPersonnelMarket(generatePersonnelMarketDataFromXML(campaign, childNode, version));
                } else if (nodeName.equalsIgnoreCase("factionStandings")) {
                    FactionStandings factionStandings = FactionStandings.generateInstanceFromXML(childNode);
                    playerForce.setFactionStandings(factionStandings);
                } else if (nodeName.equalsIgnoreCase("rankSystem")) {
                    if (!childNode.hasChildNodes()) { // we need there to be child nodes to parse from
                        continue;
                    }
                    final RankSystem rankSystem = RankSystem.generateInstanceFromXML(childNode.getChildNodes(),
                          version);
                    // If the system is valid (either not campaign or validates), set it. Otherwise,
                    // keep the default
                    if (!rankSystem.getType().isCampaign() || new RankValidator().validate(rankSystem, true)) {
                        playerForce.setRankSystemDirect(rankSystem);
                    }
                } else if (nodeName.equalsIgnoreCase("gmMode")) {
                    campaign.setGMMode(Boolean.parseBoolean(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("showOverview")) {
                    campaign.setOverviewLoadingValue(Boolean.parseBoolean(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("name")) {
                    String val = childNode.getTextContent().trim();

                    if (val.equals("null")) {
                        playerForce.setName(null);
                    } else {
                        playerForce.setName(val);
                    }
                } else if (nodeName.equalsIgnoreCase("campaignStartDate")) {
                    String campaignStartDate = childNode.getTextContent().trim();

                    if (campaignStartDate.equals("null")) {
                        campaign.setCampaignStartDate(null);
                    } else {
                        campaign.setCampaignStartDate(LocalDate.parse(campaignStartDate));
                    }
                } else if (nodeName.equalsIgnoreCase("overtime")) {
                    campaign.setOvertime(Boolean.parseBoolean(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("astechPool")) {
                    int size = parseInt(childNode.getTextContent().trim());
                    playerForce.getHumanResources().setAsTechPool(size);
                } else if (nodeName.equalsIgnoreCase("astechPoolMinutes")) {
                    int minutes = parseInt(childNode.getTextContent().trim());
                    playerForce.getHumanResources().setSavedAsTechPoolMinutes(minutes);
                } else if (nodeName.equalsIgnoreCase("astechPoolOvertime")) {
                    int overtime = parseInt(childNode.getTextContent().trim());
                    playerForce.getHumanResources().setSavedAsTechPoolOvertime(overtime);
                } else if (nodeName.equalsIgnoreCase("medicPool")) {
                    int size = parseInt(childNode.getTextContent().trim());
                    playerForce.getHumanResources().setMedicPool(size);
                } else if (nodeName.equalsIgnoreCase("tempCrewPools")) {
                    NodeList tempCrewNodes = childNode.getChildNodes();
                    for (int i = 0; i < tempCrewNodes.getLength(); i++) {
                        Node tempCrewNode = tempCrewNodes.item(i);
                        if (tempCrewNode.getNodeName().equalsIgnoreCase("tempCrewPool")) {
                            String roleStr = null;
                            int size = 0;

                            NodeList poolDataNodes = tempCrewNode.getChildNodes();
                            for (int j = 0; j < poolDataNodes.getLength(); j++) {
                                Node dataNode = poolDataNodes.item(j);
                                String dataNodeName = dataNode.getNodeName();

                                if (dataNodeName.equalsIgnoreCase("role")) {
                                    roleStr = dataNode.getTextContent().trim();
                                } else if (dataNodeName.equalsIgnoreCase("size")) {
                                    size = parseInt(dataNode.getTextContent().trim());
                                }
                            }

                            if (roleStr != null) {
                                try {
                                    PersonnelRole role = PersonnelRole.valueOf(roleStr);
                                    playerForce.getHumanResources().setTempCrewPool(campaign, role, size);
                                } catch (IllegalArgumentException e) {
                                    LOGGER.warn("Unknown PersonnelRole: {}", roleStr);
                                }
                            }
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("fieldKitchenWithinCapacity")) {
                    playerForce
                          .setFieldKitchenWithinCapacity(Boolean.parseBoolean(childNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("mashTheatreCapacity")) {
                    int mashTheatreCapacity = parseInt(childNode.getTextContent().trim());
                    playerForce.setMashTheatreCapacity(mashTheatreCapacity);
                } else if (nodeName.equalsIgnoreCase("repairBaysRented")) {
                    int repairBaysRented = parseInt(childNode.getTextContent().trim());
                    playerForce.setRepairBaysRented(repairBaysRented);
                } else if (nodeName.equalsIgnoreCase("supportCommandFormationId")) {
                    playerForce.setSupportCommandFormationId(parseInt(childNode.getTextContent().trim(),
                          FORMATION_NONE));
                } else if (nodeName.equalsIgnoreCase("id")) {
                    campaign.setId(UUID.fromString(childNode.getTextContent().trim()));
                }
            } catch (Exception e) {
                LOGGER.error("", e);
            }
        }

    }

    private static void processPlanetarySystemOverrides(Campaign campaign, Node parentNode)
          throws CampaignXmlParseException {
        try {
            campaign.setPlanetarySystemOverrides(PlanetarySystemCampaignXmlIO.parse(parentNode));
        } catch (IOException ex) {
            throw new CampaignXmlParseException(ex);
        }
    }

    private static void processPersonnelNodes(Campaign campaign, Node wn, Version version) {
        LOGGER.info("Loading Personnel Nodes from XML...");

        LocalPersonnel.loadFromXML(wn, campaign, version);

        // <50.10 compatibility handler (moves old SPA-based Edge to current Attribute-based)
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            performEdgeConversion(campaign, person);
        }

        // <51.01 compatibility handler: the retired Natural Aptitude SPAs were converted as each person loaded; tell
        // the player about any that couldn't be
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            person.reportUnresolvedLegacyNaturalAptitudes(campaign);
            // The removed Transport Negotiator SPA was refunded as each person loaded
            person.logLegacyTransportNegotiatorRefund(campaign);
        }

        // <51.01 compatibility handler: technicians from before the granular Tech/... skills existed carry only their
        // global tech skill, so give them the supplementary specialist skills their profession now expects. Skipped when
        // the campaign uses only the global tech skills, where the granular skills would go unused.
        if (version.isLowerThan(new Version("0.51.01"))
                  && !campaign.getCampaignOptions().get(CampaignOption.USE_GLOBAL_TECH_SKILLS_ONLY)) {
            for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
                TechnicianSkills.addMissingSkills(person);
            }
        }

        // this block verifies all in-use academies are valid
        List<String> missingList = new ArrayList<>();

        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            String academySet = person.getEduAcademySet();
            String academyNameInSet = person.getEduAcademyNameInSet();

            if ((academyNameInSet != null) && (EducationController.getAcademy(academySet, academyNameInSet) == null)) {
                String message = academyNameInSet + " from set " + academySet;
                if ((!missingList.contains(message)) && (!missingList.contains('\n' + message))) {
                    missingList.add((missingList.isEmpty() ? "" : "\n") + message);
                }
            }
        }

        if (!missingList.isEmpty()) {
            throw new NullPointerException(missingList.toString());
        }

        LOGGER.info("Load Personnel Nodes Complete!");
    }

    /**
     * Migrates persons mid-journey on legacy saves (pre-location-tree) into real {@link CurrentLocation} nodes so they
     * are handled by the location-aware travel code.
     *
     * <p>For each person in JOURNEY_TO_CAMPUS or JOURNEY_FROM_CAMPUS whose location chain contains
     * no {@link CurrentLocation}, a new {@code CurrentLocation} is created at the target system (academy system for
     * outbound, campaign current system for return). Transit time is the legacy journey's remaining days, and the
     * node is given an in-system path so normal {@code newDay()} processing carries it to the planet. Return nodes
     * are parented under the main force, outbound nodes under the academy campus.</p>
     */
    static void migrateLegacyEducationTravel(Campaign campaign) {
        // Phase 1: scan for persons that need migration. All per-person logging here is DEBUG
        // so post-refactor saves (where everyone is skipped) produce no INFO noise.
        List<Person> toMigrate = new ArrayList<>();
        for (Person person : campaign.getPlayerForce().allPersonnel()) {
            EducationStage stage = person.getEduEducationStage();
            if (stage != EducationStage.JOURNEY_TO_CAMPUS
                      && stage != EducationStage.JOURNEY_FROM_CAMPUS
                      && stage != EducationStage.EDUCATION
                      && stage != EducationStage.GRADUATING
                      && stage != EducationStage.DROPPING_OUT) {
                continue;
            }

            // Skip persons already queued for (but not yet dispatched) travel — processPendingTravel re-queued them
            // and they still sit at their origin. Migrating would wrongly move them into a travel node/campus.
            if (campaign.getCampaignLocationManager().isQueuedForTravel(person)) {
                LOGGER.debug("migrateLegacyEducationTravel: skipping {} — queued in pendingTravel (stage={})",
                      person.getFullTitle(), stage);
                continue;
            }

            Academy academy = getAcademy(person.getEduAcademySet(), person.getEduAcademyNameInSet());
            if (academy != null && academy.isHomeSchool()) {
                LOGGER.debug("migrateLegacyEducationTravel: skipping {} — homeSchool", person.getFullTitle());
                continue;
            }

            if (stage == EducationStage.EDUCATION
                      || stage == EducationStage.GRADUATING
                      || stage == EducationStage.DROPPING_OUT) {
                // Skip persons whose parent was already set to a non-Campaign-Personnel node
                // during XML parsing (e.g., reconnected by an earlier load step). Without this
                // guard, resolveAcademySystemId may return the wrong system for multi-location
                // academies, creating a duplicate campus and displacing the person.
                ILocation parentLocation = person.getParentLocation();
                if (parentLocation != null
                          && !(parentLocation instanceof LocalPersonnel personnel
                                     && personnel.getParentLocation() instanceof Detachment)) {
                    LOGGER.debug("migrateLegacyEducationTravel: skipping {} — already reconnected (stage={})",
                          person.getFullTitle(), stage);
                    continue;
                }
                // If a FixedLocation campus already holds this person's ID (post-refactor save),
                // reconnectPersonsToTravelLocations will handle them.
                if (hasFixedCampusPendingFor(campaign, person)) {
                    LOGGER.debug(
                          "migrateLegacyEducationTravel: skipping {} — pending in FixedLocation campus (stage={})",
                          person.getFullTitle(),
                          stage);
                    continue;
                }
            } else {
                // Journey stages: skip if a travel node already holds this person's pending ID
                // (post-refactor save) — reconnectPersonsToTravelLocations will place them correctly.
                if (hasTravelNodePendingFor(campaign, person)) {
                    LOGGER.debug("migrateLegacyEducationTravel: skipping {} — pending in travel node (stage={})",
                          person.getFullTitle(), stage);
                    continue;
                }
            }

            LOGGER.debug("migrateLegacyEducationTravel: {} needs migration (stage={}, academy='{}', set='{}')",
                  person.getFullTitle(), stage, person.getEduAcademyNameInSet(), person.getEduAcademySet());
            toMigrate.add(person);
        }

        // Phase 2: migrate. Only runs (and only logs at INFO) when legacy persons are found.
        if (toMigrate.isEmpty()) {
            LOGGER.debug("migrateLegacyEducationTravel: no persons need legacy migration");
            return;
        }

        LOGGER.info("migrateLegacyEducationTravel: {} persons require legacy migration", toMigrate.size());
        int campusMigrated = 0;
        int travelMigrated = 0;

        for (Person person : toMigrate) {
            EducationStage stage = person.getEduEducationStage();

            if (stage == EducationStage.EDUCATION
                      || stage == EducationStage.GRADUATING
                      || stage == EducationStage.DROPPING_OUT) {
                String systemId = resolveAcademySystemId(campaign, person);
                if (systemId == null) {
                    LOGGER.warn("migrateLegacyEducationTravel: could not resolve academy system for {} (stage={})"
                                      + " — skipping campus placement", person.getFullTitle(), stage);
                    continue;
                }
                AcademyCampusLocation campusLocation = campaign.getCampaignLocationManager()
                                                             .getOrCreateCampusLocation(campaign,
                                                                   person.getEduAcademySet(),
                                                                   person.getEduAcademyNameInSet(),
                                                                   systemId);
                if (campusLocation != null) {
                    LOGGER.info("migrateLegacyEducationTravel: placed {} at campus '{}' in system {}",
                          person.getFullTitle(), person.getEduAcademyNameInSet(), systemId);
                    person.setParent(campusLocation.getPersonnel());
                    campusMigrated++;
                } else {
                    LOGGER.warn("migrateLegacyEducationTravel: getOrCreateCampusLocation returned null for {}"
                                      + " (academy='{}', system='{}') — skipping", person.getFullTitle(),
                          person.getEduAcademyNameInSet(), systemId);
                }
                continue;
            }

            // Journey stages: outbound travel arrives at the academy, return travel at the main force
            String systemId = resolveAcademySystemId(campaign, person);
            if (systemId == null) {
                LOGGER.warn("migrateLegacyEducationTravel: could not resolve academy system for {} (stage={})"
                                  + " — skipping travel node creation", person.getFullTitle(), stage);
                continue;
            }
            PlanetarySystem academySystem = campaign.getSystemById(systemId);
            if (academySystem == null) {
                LOGGER.warn("migrateLegacyEducationTravel: system '{}' not found for {} (stage={})"
                                  + " — skipping travel node creation", systemId, person.getFullTitle(), stage);
                continue;
            }
            boolean isReturning = stage == EducationStage.JOURNEY_FROM_CAMPUS;
            PlanetarySystem targetSystem = academySystem;
            if (isReturning && (campaign.getCurrentSystem() != null)) {
                targetSystem = campaign.getCurrentSystem();
            }

            double transitTime = Math.max(0, person.getEduJourneyTime() - person.getEduDaysOfTravel());
            LOGGER.info(
                  "migrateLegacyEducationTravel: creating travel node for {} (stage={}, system={}, transitTime={} days)",
                  person.getFullTitle(),
                  stage,
                  targetSystem.getId(),
                  transitTime);

            CurrentLocation travelLocation = new CurrentLocation(targetSystem, transitTime);
            if (transitTime > 0) {
                travelLocation.setJumpPath(LocationUtils.inSystemPath(targetSystem));
            }
            if (isReturning) {
                LOGGER.info("migrateLegacyEducationTravel: parenting return travel node under the main force for {}",
                      person.getFullTitle());
                travelLocation.setParent(campaign.getPlayerForce().getForceDetachment());
            } else {
                AcademyCampusLocation campusLocation = campaign.getCampaignLocationManager()
                                                             .getOrCreateCampusLocation(campaign,
                                                                   person.getEduAcademySet(),
                                                                   person.getEduAcademyNameInSet(),
                                                                   systemId);
                if (campusLocation != null) {
                    LOGGER.info("migrateLegacyEducationTravel: parenting travel node under campus '{}' for {}",
                          person.getEduAcademyNameInSet(), person.getFullTitle());
                    travelLocation.setParent(campusLocation);
                }
            }
            person.setParent(travelLocation);
            campaign.getCampaignLocationManager().addLocation(travelLocation);
            travelMigrated++;
        }

        LOGGER.info("migrateLegacyEducationTravel: complete — {} placed at campus, {} given travel nodes",
              campusMigrated, travelMigrated);
    }

    private static void processCombatTeamNodes(Campaign campaign, Node workingNode,
          List<LegacyMissionRelink> pendingMissionRelinks) {
        NodeList workingNodes = workingNode.getChildNodes();

        // Okay, let's iterate through the children, eh?
        for (int x = 0; x < workingNodes.getLength(); x++) {
            Node wn2 = workingNodes.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("lance") && !wn2.getNodeName().equalsIgnoreCase("combatTeam")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in combatTeam nodes: {}", wn2.getNodeName());
                continue;
            }

            CombatTeam combatTeam = CombatTeam.generateInstanceFromXML(wn2);

            if (combatTeam != null) {
                campaign.getPlayerForce().addCombatTeam(combatTeam);

                // Missions are now UUID-keyed; a combat team that came in with a legacy integer mission id has had it
                // dropped by its own parse. Capture the raw legacy id so it can be re-hooked to the converted contract.
                if (combatTeam.getMissionId() == null) {
                    Integer legacyMissionId = intChildValue(wn2, "missionId");
                    if (legacyMissionId != null) {
                        pendingMissionRelinks.add(new LegacyMissionRelink(legacyMissionId, combatTeam::setMissionId));
                    }
                }
            }
        }
    }

    /**
     * Processes the child nodes of a given XML node to extract and register past version information in the specified
     * campaign.
     * <p>
     * This method iterates through all child nodes of the supplied {@code workingNode}, identifies elements named
     * "pastVersion", and creates {@link Version} objects from their text content. Each parsed version is added to the
     * campaign's list of past versions if it is not already present. Unknown node types encountered in this context are
     * logged as errors.
     * <p>
     * After processing, if the campaign's list of past versions is empty, a warning is logged. The method also ensures
     * the current application version is included in the list if it was not already present.
     *
     * @param campaign    the {@link Campaign} instance to be updated with past version information
     * @param workingNode the XML {@link Node} whose child nodes contain past version data to be processed
     */
    private static void processPastVersionNodes(Campaign campaign, Node workingNode) {
        NodeList childNodes = workingNode.getChildNodes();

        // Iterate through the children (past versions)
        for (int x = 0; x < childNodes.getLength(); x++) {
            Node childNode = childNodes.item(x);

            // If it's not an element node, we ignore it.
            if (childNode.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            // If the node name isn't correct, we ignore it.
            if (!childNode.getNodeName().equalsIgnoreCase("pastVersion")) {
                LOGGER.error("Incorrect node loaded in Past Version nodes: {}", childNode.getNodeName());
                continue;
            }

            // Otherwise, we add it to the list of past versions
            Version pastVersion = new Version(childNode.getTextContent());
            if (!campaign.getPastVersions().contains(pastVersion)) {
                campaign.addPastVersion(pastVersion);
            }
        }
        List<Version> pastVersions = campaign.getPastVersions();
        if (pastVersions.isEmpty()) {
            LOGGER.info("No past versions found in campaign file.");
        }

        // Add the current version (if it's missing)
        if (!pastVersions.contains(MHQConstants.VERSION)) {
            LOGGER.info("Current version {} not found in past versions list. Adding it.", MHQConstants.VERSION);
            campaign.addPastVersion(MHQConstants.VERSION);
        }
    }

    /**
     * &lt;51.02 compatibility handler: triple-strength myomer and prosthetic leg MASC are now worked out each day from
     * the prosthetics a person carries, as dermal armour already was. Anyone holding one of these implants with none
     * of the prosthetics behind it has them recorded, so the daily check doesn't take the implant away.
     *
     * <p>This runs once loading is complete, rather than alongside the personnel nodes, so it reaches saves that
     * wrap their personnel in {@code <humanResources>} as well as older saves with a top-level {@code <personnel>}
     * node.</p>
     *
     * @param campaign the campaign that has just been loaded
     * @param version  the version the save was written by
     */
    static void migrateDerivedImplantProsthetics(Campaign campaign, Version version) {
        if (version.isLowerThan(new Version("0.51.02"))
                  && campaign.getCampaignOptions().get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)) {
            for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
                AdvancedMedicalAlternateImplants.recordMissingDerivedImplantProsthetics(campaign, person);
            }
        }
    }

    /**
     * Removes any dead prisoners still on the roster.
     *
     * <p>Prisoners are removed from the roster when they die, but earlier versions left them there, where the player
     * could still free, execute, or ransom them.</p>
     *
     * @param campaign the campaign that has just been loaded
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void removeDeadPrisoners(Campaign campaign) {
        ForceHumanResources humanResources = campaign.getPlayerForce().getHumanResources();
        List<Person> deadPrisoners = humanResources.getPersonnel().stream().filter(Person::isDeadPrisoner).toList();

        for (Person prisoner : deadPrisoners) {
            LOGGER.info("Removing dead prisoner from the roster: {}", prisoner.getFullTitle());
            humanResources.removePerson(campaign, prisoner);
        }
    }

    private static void cleanupGhostKills(Campaign retVal) {
        // check for kills with missing person references
        List<Kill> ghostKills = new ArrayList<>();
        for (Kill k : retVal.getKills()) {
            if (null == k.getPilotId()) {
                ghostKills.add(k);
            }
        }

        for (Kill k : ghostKills) {
            if (null == k.getPilotId()) {
                retVal.removeKill(k);
            }
        }
    }

    private static void processLocations(Campaign campaign, Node wn) {
        NodeList children = wn.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            AbstractLocation location = AbstractLocation.generateInstanceFromXML(child, campaign);
            if (location != null) {
                campaign.getCampaignLocationManager().addLocation(location);
            }
        }
    }

    private static void initializeBaseUnit(Unit unit, Campaign campaign) {
        unit.setCampaign(campaign);
        unit.fixReferences(campaign);

        if (unit.getRefit() != null) {
            unit.getRefit().fixReferences(campaign);
            unit.getRefit().reCalc();
            if (!unit.getRefit().isCustomJob() && !unit.getRefit().kitFound()) {
                campaign.getPlayerForce().getShoppingList().addShoppingItemWithoutChecking(unit.getRefit());
            }
        }

        if ((unit.getFormationId() > 0)) {
            int id = unit.getFormationId();
            if (campaign.getPlayerForce().getFormation(id) == null) {
                unit.setFormationId(FORMATION_NONE);
            }
        }

        WithdrawnInfernoSrmAmmoCleanup.cleanUnit(unit);
        final EquipmentUnscrambler unscrambler = EquipmentUnscrambler.create(unit);
        final EquipmentUnscramblerResult result = unscrambler.unscramble();
        if (!result.succeeded()) {
            LOGGER.warn(result.getMessage());
        }

        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            if (unit.hasTransportedUnits(campaignTransportType)) {
                campaign.updateTransportInTransports(campaignTransportType, unit);
            }
        }
    }

    private static void processPlayerBaseNodes(Campaign campaign, Node wn, Version version) {
        NodeList nodeList = wn.getChildNodes();
        for (int x = 0; x < nodeList.getLength(); x++) {
            Node wn2 = nodeList.item(x);
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            if (wn2.getNodeName().equalsIgnoreCase("playerBase")) {
                PlayerBase base = PlayerBase.generateInstanceFromXML(wn2, campaign, version);
                if (base != null) {
                    campaign.getCampaignLocationManager().addPlayerBase(base);
                    for (UUID personId : base.drainPendingPersonIds()) {
                        Person person = campaign.getPlayerForce().getHumanResources().getPerson(personId);
                        if (person != null) {
                            person.setParent(base.getBasePersonnel());
                        }
                    }
                    for (ILocation child : base.getChildLocations()) {
                        if (child instanceof AcademyCampusLocation campus) {
                            drainCampusPersons(campaign, campus);
                        }
                    }
                    base.drainPendingBaseWarehouseParts();
                    // The base's units are already in its hangar; they still need registering like the main force's
                    for (Unit unit : base.drainPendingBaseHangarUnits()) {
                        campaign.registerPlacedUnit(unit);
                    }
                }
            }
        }
    }

    private static void processFinances(Campaign retVal, Node wn) {
        LOGGER.info("Loading Finances from XML...");
        Finances f = Finances.generateInstanceFromXML(wn);
        retVal.getPlayerForce().setFinances(f);
        LOGGER.info("Load of Finances complete!");
    }

    /**
     * Legacy for milestone 0.50.11 saves. Replaced by {@link #processFormations}. Do not remove until the next
     * milestone.
     */
    @Deprecated(since = "0.50.11")
    private static void processForces(Campaign retVal, Node wn, Version version) {
        LOGGER.info("Loading Force Organization from XML...");

        NodeList wList = wn.getChildNodes();

        boolean foundForceAlready = false;
        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("force")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in Forces nodes: {}", wn2.getNodeName());

                continue;
            }

            if (!foundForceAlready) {
                Formation f = Formation.generateInstanceFromXML(wn2, retVal, version);
                if (null != f) {
                    retVal.getPlayerForce().setFormations(f);
                    foundForceAlready = true;
                }
            } else {
                LOGGER.error("More than one type-level force found");
            }
        }

        recalculateCombatTeams(retVal);
        LOGGER.info("Load of Force Organization complete!");
    }

    private static void processFormations(Campaign retVal, Node wn, Version version) {
        LOGGER.info("Loading Formation Organization from XML...");

        NodeList wList = wn.getChildNodes();

        boolean foundFormationAlready = false;
        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("formation")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in Formations nodes: {}", wn2.getNodeName());

                continue;
            }

            if (!foundFormationAlready) {
                Formation f = Formation.generateInstanceFromXML(wn2, retVal, version);
                if (null != f) {
                    retVal.getPlayerForce().setFormations(f);
                    foundFormationAlready = true;
                }
            } else {
                LOGGER.error("More than one type-level formation found");
            }
        }

        recalculateCombatTeams(retVal);
        LOGGER.info("Load of Formation Organization complete!");
    }

    /**
     * After {@link #postProcessParts} wires up unit references, parts that belong to base-hangar units are still
     * locationNode-parented to the campaign warehouse (where they were loaded). Move them to the correct base warehouse
     * so that {@link Part#getWarehouse()} returns the local warehouse for that base, keeping spare-part searches and
     * fix-button availability scoped to the base the unit is stationed at.
     */
    private static void rehomeBaseHangarUnitParts(Campaign campaign) {
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            LocalWarehouse baseWarehouse = base.getBaseWarehouse();
            base.getBaseHangar().forEachUnit(unit -> {
                for (Part part : unit.getParts()) {
                    LocalWarehouse current = part.getWarehouse();
                    if (current != baseWarehouse) {
                        current.removePart(part);
                        baseWarehouse.addPart(part);
                    }
                }
            });
        }
    }

    /**
     * Inferno ammo for infantry SRM launchers was withdrawn (TechManual pp. 350-352 errata); turn any left in a
     * warehouse into standard ammo for the same launcher.
     */
    private static void cleanWithdrawnInfernoSrmStock(Campaign campaign) {
        WithdrawnInfernoSrmAmmoCleanup.cleanWarehouse(campaign.getPlayerForce().getWarehouse());
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            WithdrawnInfernoSrmAmmoCleanup.cleanWarehouse(base.getBaseWarehouse());
        }
    }

    private static void performEdgeConversion(Campaign campaign, Person person) {
        for (Enumeration<IOption> i = person.getOptions().getOptions(); i.hasMoreElements(); ) {
            IOption ability = i.nextElement();
            if (OptionsConstants.EDGE.equals(ability.getName())) {
                Object object = ability.getValue();
                if (object instanceof Integer oldEdge) {
                    // Either we've already converted, or there is nothing to convert. Regardless, we're done here.
                    if (oldEdge == 0) {
                        return;
                    }

                    person.setAttributeScore(SkillAttribute.EDGE, oldEdge);
                    int newEdge = person.getAttributeScore(SkillAttribute.EDGE);
                    int difference = oldEdge - newEdge;
                    if (difference > 0) { // We were unable to convert some over
                        int edgeCost = campaign.getCampaignOptions().get(CampaignOption.EDGE_COST);
                        int rebate = edgeCost * difference;
                        person.awardXP(campaign, rebate);
                        campaign.addReport(GENERAL, getFormattedTextAt(RESOURCE_BUNDLE,
                              "CampaignXmlParser.compatibility.edge",
                              spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG,
                              person.getHyperlinkedFullTitle(), difference, rebate));
                    }

                    person.setCurrentEdge(person.getEdge()); // We're resetting everyone's Edge as a kindness
                    ability.setValue(0); // This is our marker that conversion has been done.
                } else {
                    LOGGER.error("Unknown Object type {} loaded into Edge compatibility handler from {}",
                          object.getClass().getSimpleName(), ability.getName());
                }
                return;
            }
        }
    }

    /**
     * Ensures that married personnel have sexual preferences compatible with their current spouse.
     *
     * <p>This method iterates through all personnel and, for those who are married, updates their romantic
     * preferences to include their spouse's gender. This is used to bring campaigns older than 0.50.10 up to date with
     * the new sexuality tracking.</p>
     *
     * <p><b>Note A:</b> This method adds to existing preferences rather than replacing them, allowing characters
     * to remain bisexual if they were previously attracted to multiple genders.</p>
     *
     * <p><b>Note B:</b> This approach has to be used, rather than self-correcting during person-load, as the spouse
     * may not have been substantiated when person is loaded.</p>
     *
     * @param personnel the collection of {@link Person} objects to process
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void correctSexualPreferencesForCurrentSpouse(Collection<Person> personnel) {
        for (Person person : personnel) {
            Person spouse = person.getGenealogy().getSpouse();

            if (spouse != null) {
                Gender spouseGender = spouse.getGender();

                if (spouseGender.isMale()) { // the Male/Female checks include n.b. persons
                    person.setPrefersMen(true);
                } else if (spouseGender.isFemale()) {
                    person.setPrefersWomen(true);
                }
            }
        }
    }

    /**
     * Reconnects persons, units, and parts to their travel {@link CurrentLocation} nodes after a save/load.
     *
     * <p>During save, each {@link CurrentLocation} writes the IDs of its direct children
     * ({@link Person}, {@link Unit}, {@link Part}). On load those parent links are lost because the
     * {@link LocationNode} tree is not serialized directly. This pass restores them by looking each item up in the
     * campaign's data structures and re-parenting it under the correct travel node.</p>
     *
     * <p>Units and parts in transit have already been placed in their destination hangar/warehouse
     * data structure at dispatch time, so the lookup searches base hangars/warehouses as well as the campaign's main
     * collections.</p>
     */
    private static void reconnectPersonsToTravelLocations(Campaign campaign) {
        for (AbstractLocation location : campaign.getCampaignLocationManager().getLocations()) {
            if (location instanceof AbstractMobileLocation travelLocation) {
                // Orphaned, non-transiting travel nodes are stale transit records.
                // They appear in <locations> (rather than inside a <playerBase>) because
                // setParent() failed at dispatch time, leaving their locationNode unparented.
                // Items that arrived (processPlayerBaseNodes already re-homed them) must NOT
                // be re-parented here, as that would detach them from their base. Items whose
                // save pre-dates the arrival-tracking fix fall back to main force so they
                // remain visible rather than becoming invisible.
                boolean isOrphaned = !travelLocation.isParented();
                boolean isActivelyInTransit = isActivelyInTransit(travelLocation);
                if (isOrphaned && !isActivelyInTransit) {
                    // Drain pending IDs so the loop below is skipped. Any person not already
                    // re-homed by processPlayerBaseNodes falls back to main force.
                    for (UUID personId : travelLocation.drainPendingPersonIds()) {
                        Person person = campaign.getPlayerForce().getHumanResources().getPerson(personId);
                        if (person != null && !person.isParented()) {
                            person.setParent(campaign.getPlayerForce().getPersonnel());
                            LOGGER.warn("reconnectPersonsToTravelLocations: person {} had no parent "
                                              + "(orphaned arrived node); re-homed to main force", personId);
                        }
                    }
                    for (UUID unitId : travelLocation.drainPendingUnitIds()) {
                        Unit unit = findUnitAnywhere(campaign, unitId);
                        if (unit != null && !unit.isParented()) {
                            LocationNode.LocationManager.setLocation(unit, campaign.getPlayerForce().getHangar());
                            LOGGER.warn("reconnectPersonsToTravelLocations: unit {} had no parent "
                                              + "(orphaned arrived node); re-homed to main hangar", unitId);
                        }
                    }
                    for (Part part : drainPendingParts(campaign, travelLocation)) {
                        if (!part.isParented()) {
                            LocationNode.LocationManager.setLocation(part, campaign.getPlayerForce().getWarehouse());
                            LOGGER.warn("reconnectPersonsToTravelLocations: part {} had no parent "
                                              + "(orphaned arrived node); re-homed to main warehouse", part.getId());
                        }
                    }
                    continue;
                }

                // Persons traveling — parented under the travel node
                for (UUID personId : travelLocation.drainPendingPersonIds()) {
                    Person person = campaign.getPlayerForce().getHumanResources().getPerson(personId);
                    if (person != null) {
                        person.setParent(travelLocation);
                    } else {
                        LOGGER.warn("reconnectPersonsToTravelLocations: person {} not found in campaign", personId);
                    }
                }

                // Units in transit — in base hangar data structure, but LocationNode under the travel node
                for (UUID unitId : travelLocation.drainPendingUnitIds()) {
                    Unit unit = findUnitAnywhere(campaign, unitId);
                    if (unit != null) {
                        LocationNode.LocationManager.setLocation(unit, travelLocation);
                    }
                }

                // Parts in transit — in base warehouse data structure, but LocationNode under the travel node
                for (Part part : drainPendingParts(campaign, travelLocation)) {
                    LocationNode.LocationManager.setLocation(part, travelLocation);
                }

            }

            // Persons at campus — parented under the campus's Personnel sub-node
            if (location instanceof FixedLocation fixedLocation) {
                for (ILocation campusNode : fixedLocation.getChildLocations()) {
                    if (campusNode instanceof AcademyCampusLocation campusLocation) {
                        drainCampusPersons(campaign, campusLocation);
                    }
                }
            }
        }

        // Persons at campaign-root campuses (homeSchool) — same pattern as FixedLocation campuses above.
        // Campaign itself is not in campaign.getCampaignLocationManager().getLocations(), so its direct campus children are never
        // visited by the loop above.
        for (ILocation location : campaign.getPlayerForce().getForceDetachment().getChildLocations()) {
            if (location instanceof AcademyCampusLocation campusLocation) {
                drainCampusPersons(campaign, campusLocation);
            }
        }
    }

    private static void drainCampusPersons(Campaign campaign, AcademyCampusLocation campus) {
        for (UUID personId : campus.drainPendingPersonIds()) {
            Person person = campaign.getPlayerForce().getHumanResources().getPerson(personId);
            if (person != null) {
                person.setParent(campus.getPersonnel());
            } else {
                LOGGER.warn("drainCampusPersons: person {} not found in campaign", personId);
            }
        }
    }

    /**
     * A travel node is actively in transit when it still has a live journey: an interplanetary {@link CurrentLocation}
     * with a non-empty jump path, or a {@link mekhq.campaign.GroundTransitLocation} still counting down its overland
     * transit time. Arrived-but-not-yet-drained nodes are not.
     */
    private static boolean isActivelyInTransit(AbstractMobileLocation travelLocation) {
        if (travelLocation instanceof CurrentLocation currentLocation) {
            return currentLocation.getJumpPath() != null && !currentLocation.getJumpPath().isEmpty();
        }
        return travelLocation.isInTransit();
    }

    /** Searches every detachment's hangar, then all base hangars, for a unit by UUID. */
    private static @Nullable Unit findUnitAnywhere(Campaign campaign, UUID unitId) {
        Unit unit = campaign.getPlayerForce().findUnit(unitId);
        if (unit != null) {
            return unit;
        }
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            unit = base.getBaseHangar().getUnit(unitId);
            if (unit != null) {
                return unit;
            }
        }
        return null;
    }

    /**
     * Re-queues travel that was queued but not yet drained when the campaign was saved. Each {@code <route>} names a
     * destination and its travelers; resolved travelers are re-queued via {@link CampaignLocationManager#queueTravel},
     * which recomputes their origin from their current location. Routes whose destination or travelers cannot be
     * resolved are skipped with a warning.
     */
    private static void processPendingTravel(Campaign campaign, Node pendingTravelNode) {
        NodeList routes = pendingTravelNode.getChildNodes();
        for (int i = 0; i < routes.getLength(); i++) {
            Node routeNode = routes.item(i);
            if (routeNode.getNodeType() != Node.ELEMENT_NODE || !routeNode.getNodeName().equalsIgnoreCase("route")) {
                continue;
            }
            ILocation destination = ILocation.resolveReferenceFromXML(campaign, routeNode);
            if (destination == null) {
                LOGGER.warn("processPendingTravel: could not resolve destination for a queued route — skipping");
                continue;
            }
            List<ILocation> travelers = resolvePendingTravelers(campaign, routeNode);
            if (!travelers.isEmpty()) {
                campaign.getCampaignLocationManager().queueTravel(travelers, destination);
            }
        }
    }

    private static List<ILocation> resolvePendingTravelers(Campaign campaign, Node routeNode) {
        List<ILocation> travelers = new ArrayList<>();
        NodeList children = routeNode.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String text = child.getTextContent().trim();
            switch (child.getNodeName()) {
                case "personId" -> {
                    final UUID id = parseUuidOrNull(text);
                    Person person = campaign.getPlayerForce().getHumanResources().getPerson(id);
                    addIfNotNull(travelers, person, "person", text);
                }
                case "unitId" -> {
                    Unit unit = campaign.getUnit(parseUuidOrNull(text));
                    addIfNotNull(travelers, unit, "unit", text);
                }
                case "partUniqueId" -> {
                    UUID partId = parseUuidOrNull(text);
                    Part part = (partId == null)
                                      ? null
                                      : campaign.getCampaignLocationManager().findPartAnywhere(campaign, partId);
                    addIfNotNull(travelers, part, "part", text);
                }
                case "partId" -> {
                    Integer partId = parsePartId(text);
                    Part part = (partId == null)
                                      ? null
                                      : campaign.getCampaignLocationManager().findPartByLegacyNumber(campaign, partId);
                    addIfNotNull(travelers, part, "part", text);
                }
                default -> { /* destination tags and whitespace */ }
            }
        }
        return travelers;
    }

    private static void addIfNotNull(List<ILocation> travelers, @Nullable ILocation traveler, String type,
          String id) {
        if (traveler != null) {
            travelers.add(traveler);
        } else {
            LOGGER.warn("processPendingTravel: queued {} {} not found — skipping", type, id);
        }
    }

    private static @Nullable UUID parseUuidOrNull(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * The parts a travel location named in the save, by identity or, in an older save, by number. Each name is used
     * once; a part that is no longer in the campaign is skipped.
     */
    private static List<Part> drainPendingParts(Campaign campaign, AbstractMobileLocation travelLocation) {
        List<Part> parts = new ArrayList<>();
        CampaignLocationManager locationManager = campaign.getCampaignLocationManager();
        for (UUID partId : travelLocation.drainPendingPartUniqueIds()) {
            Part part = locationManager.findPartAnywhere(campaign, partId);
            if (part != null) {
                parts.add(part);
            }
        }
        for (int legacyNumber : travelLocation.drainPendingPartIds()) {
            Part part = locationManager.findPartByLegacyNumber(campaign, legacyNumber);
            if (part != null) {
                parts.add(part);
            }
        }
        return parts;
    }

    private static @Nullable Integer parsePartId(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void postProcessWarehouse(LocalWarehouse warehouse, Campaign retVal, List<Part> removeParts) {
        Map<Integer, Part> replaceParts = new HashMap<>();
        for (Part prt : warehouse.getParts()) {
            prt.fixReferences(retVal);

            // Remove fundamentally broken equipment parts
            if (((prt instanceof EquipmentPart) && ((EquipmentPart) prt).getType() == null) ||
                      ((prt instanceof MissingEquipmentPart) && ((MissingEquipmentPart) prt).getType() == null)) {
                LOGGER.warn("Could not find matching EquipmentType for part {}", prt.getName());
                removeParts.add(prt);
                continue;
            }

            // deal with equipment parts that are now sub typed
            if (isLegacyMASC(prt) && prt instanceof EquipmentPart equipmentPart) {
                Part replacement = new MASC(prt.getUnitTonnage(),
                      equipmentPart.getType(),
                      equipmentPart.getEquipmentNum(),
                      retVal,
                      0,
                      prt.isOmniPodded());
                replacement.setId(prt.getId());
                replacement.setUnit(prt.getUnit());
                replaceParts.put(prt.getId(), replacement);
            }

            if (isLegacyMissingMASC(prt) && prt instanceof MissingEquipmentPart equipmentPart) {
                Part replacement = new MissingMASC(prt.getUnitTonnage(),
                      equipmentPart.getType(),
                      equipmentPart.getEquipmentNum(),
                      retVal,
                      prt.getTonnage(),
                      0,
                      prt.isOmniPodded());
                replacement.setId(prt.getId());
                replacement.setUnit(prt.getUnit());
                replaceParts.put(prt.getId(), replacement);
            }
        }

        // Replace parts that need to be replaced
        for (Entry<Integer, Part> entry : replaceParts.entrySet()) {
            int partId = entry.getKey();
            Part oldPart = warehouse.getPart(partId);
            if (oldPart != null) {
                warehouse.removePart(oldPart);
            }
            warehouse.addPart(entry.getValue());
        }

        // After replacing parts, go back through and remove more broken parts
        for (Part prt : warehouse.getParts()) {
            // deal with the Weapon as Heat Sink problem from earlier versions
            if ((prt instanceof HeatSink) && !prt.getName().contains("Heat Sink")) {
                removeParts.add(prt);
                continue;
            }

            Unit u = prt.getUnit();
            if (u != null) {
                // get rid of any equipment parts without types, locations or mounted
                if (prt instanceof EquipmentPart ePart) {

                    // Null Type... parsing failure
                    if (ePart.getType() == null) {
                        removeParts.add(prt);
                        continue;
                    }

                    Mounted<?> m = u.getEntity().getEquipment(ePart.getEquipmentNum());

                    // Remove equipment parts missing mounts
                    if (m == null) {
                        removeParts.add(prt);
                        continue;
                    }

                    // Remove equipment parts without a valid location, unless they're an ammo bin
                    // as they may not have a location
                    if ((m.getLocation() == Entity.LOC_NONE) && !(prt instanceof AmmoBin)) {
                        removeParts.add(prt);
                        continue;
                    }

                    // Remove existing duplicate parts.
                    Part duplicatePart = u.getPartForEquipmentNum(ePart.getEquipmentNum(), prt.getLocation());
                    if ((duplicatePart instanceof EquipmentPart) &&
                              ePart.getType().equals(((EquipmentPart) duplicatePart).getType())) {
                        removeParts.add(prt);
                        continue;
                    }
                }
                if (prt instanceof MissingEquipmentPart) {
                    Mounted<?> m = u.getEntity().getEquipment(((MissingEquipmentPart) prt).getEquipmentNum());

                    // Remove equipment parts missing mounts
                    if (m == null) {
                        removeParts.add(prt);
                        continue;
                    }

                    // Remove missing equipment parts without a valid location, unless they're an
                    // ammo bin as they may not have a location
                    if ((m.getLocation() == Entity.LOC_NONE) && !(prt instanceof MissingAmmoBin)) {
                        removeParts.add(prt);
                        continue;
                    }
                }

                // if the type is a BayWeapon, remove
                if ((prt instanceof EquipmentPart) && (((EquipmentPart) prt).getType() instanceof BayWeapon)) {
                    removeParts.add(prt);
                    continue;
                }

                if ((prt instanceof MissingEquipmentPart) &&
                          (((MissingEquipmentPart) prt).getType() instanceof BayWeapon)) {
                    removeParts.add(prt);
                    continue;
                }

                // if actuators on units have no location (on version 1.23 and
                // earlier) then remove them and let initializeParts (called
                // later) create new ones
                if ((prt instanceof MekActuator) && (prt.getLocation() == Entity.LOC_NONE)) {
                    removeParts.add(prt);
                } else if ((prt instanceof MissingMekActuator) && (prt.getLocation() == Entity.LOC_NONE)) {
                    removeParts.add(prt);
                } else if (((u.getEntity() instanceof SmallCraft) || (u.getEntity() instanceof Jumpship)) &&
                                 ((prt instanceof EnginePart) || (prt instanceof MissingEnginePart))) {
                    // units from earlier versions might have the wrong kind of engine
                    removeParts.add(prt);
                } else {
                    u.addPart(prt);
                }
            }

            // deal with true values for sensor and life support on non-Mek heads
            if ((prt instanceof MekLocation) && (((MekLocation) prt).getLoc() != Mek.LOC_HEAD)) {
                ((MekLocation) prt).setSensors(false);
                ((MekLocation) prt).setLifeSupport(false);
            }

            if (prt instanceof MissingPart) {
                // Missing Parts should only exist on units, but there have
                // been cases where they continue to float around outside of units
                // so this should clean that up
                if (null == u) {
                    removeParts.add(prt);
                } else {
                    // run this to make sure that slots for missing parts are set as
                    // unrepairable
                    // because they will not be in missing locations
                    prt.updateConditionFromPart();
                }
            }

            // old versions didn't distinguish tank engines
            if ((prt instanceof EnginePart) && prt.getName().contains("Vehicle")) {
                boolean isHover = null != u &&
                                        u.getEntity().getMovementMode() == EntityMovementMode.HOVER &&
                                        u.getEntity() instanceof Tank;
                ((EnginePart) prt).fixTankFlag(isHover);
            }

            // clan flag might not have been properly set in early versions
            if ((prt instanceof EnginePart) &&
                      prt.getName().contains("(Clan") &&
                      (prt.getTechBase() != TechBase.CLAN)) {
                ((EnginePart) prt).fixClanFlag();
            }
            if ((prt instanceof MissingEnginePart) && (null != u) && (u.getEntity() instanceof Tank)) {
                boolean isHover = u.getEntity().getMovementMode() == EntityMovementMode.HOVER;
                ((MissingEnginePart) prt).fixTankFlag(isHover);
            }
            if ((prt instanceof MissingEnginePart) &&
                      prt.getName().contains("(Clan") &&
                      (prt.getTechBase() != TechBase.CLAN)) {
                ((MissingEnginePart) prt).fixClanFlag();
            }

            // Spare Ammo bins are useless
            if ((prt instanceof AmmoBin) && prt.isSpare()) {
                removeParts.add(prt);
            }

            if (!prt.isSpare() && prt.clearImpossibleDifficulty()) {
                LOGGER.info("Cleared impossible task difficulty on {}", prt.getName());
            }
        }
    }

    private static boolean hasFixedCampusPendingFor(Campaign campaign, Person person) {
        for (AbstractLocation location : campaign.getCampaignLocationManager().getLocations()) {
            if (!(location instanceof FixedLocation fixedLocation)) {
                continue;
            }
            for (ILocation child : fixedLocation.getChildLocations()) {
                if (child instanceof AcademyCampusLocation campus
                          && campus.containsPendingPersonId(person.getId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasTravelNodePendingFor(Campaign campaign, Person person) {
        for (AbstractLocation location : campaign.getCampaignLocationManager().getLocations()) {
            if (location instanceof CurrentLocation travelNode
                      && travelNode.containsPendingPersonId(person.getId())) {
                return true;
            }
        }
        return false;
    }

    private static void processSkillTypeNodes(Node wn, Version version) {
        LOGGER.info("Loading Skill Type Nodes from XML...");

        NodeList wList = wn.getChildNodes();

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (wn2.getNodeName().startsWith("ability-")) {
                continue;
            } else if (!wn2.getNodeName().equalsIgnoreCase("skillType")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in Skill Type nodes: {}", wn2.getNodeName());
                continue;
            }

            // TODO: make SkillType a Campaign instance
            SkillType.generateInstanceFromXML(wn2, version);
        }

        LOGGER.info("Load Skill Type Nodes Complete!");
    }

    /**
     * Processes a list of personnel who advanced in experience points (XP) from a given XML node.
     * <p>
     * This method reads the child nodes of the provided XML {@code workingNode} and extracts the personnel listed under
     * the "personWhoAdvancedInXP" nodes. It retrieves the corresponding {@link Person} objects from the provided
     * {@link Campaign} using their unique UUIDs. If a person cannot be found, an error is logged. The method returns a
     * list of processed {@link Person} objects.
     * </p>
     *
     * @param workingNode The XML node containing the "personWhoAdvancedInXP" elements to be processed.
     * @param campaign    The {@link Campaign} instance used to fetch the {@link Person} objects based on UUIDs.
     *
     * @return A {@link List} of {@link Person} objects representing the personnel who advanced in XP. If no valid
     *       personnel are found, an empty list is returned.
     */
    private static List<Person> processPersonnelWhoAdvancedInXP(Node workingNode, Campaign campaign) {
        LOGGER.info("Loading personnelWhoAdvancedInXP Nodes from XML...");

        List<Person> personWhoAdvancedInXP = new ArrayList<>();

        NodeList workingList = workingNode.getChildNodes();
        for (int x = 0; x < workingList.getLength(); x++) {
            Node childNode = workingList.item(x);

            // If it's not an element node, we ignore it.
            if (childNode.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!childNode.getNodeName().equalsIgnoreCase("personWhoAdvancedInXP")) {
                LOGGER.error("Unknown node type not loaded in personnelWhoAdvancedInXP nodes: {}",
                      childNode.getNodeName());
                continue;
            }

            final UUID id = UUID.fromString(childNode.getTextContent());
            Person person = campaign.getPlayerForce().getHumanResources().getPerson(id);

            if (person == null) {
                LOGGER.error("Unknown UUID: {}", childNode.getTextContent());
            }

            personWhoAdvancedInXP.add(person);
        }

        LOGGER.info("Load personWhoAdvancedInXP Nodes Complete!");
        return personWhoAdvancedInXP;
    }

    private static List<UUID> processAutomatedMothballNodes(Node workingNode) {
        LOGGER.info("Loading Automated Mothball Nodes from XML...");

        List<UUID> mothballedUnits = new ArrayList<>();

        NodeList workingList = workingNode.getChildNodes();
        for (int x = 0; x < workingList.getLength(); x++) {
            Node childNode = workingList.item(x);

            // If it's not an element node, we ignore it.
            if (childNode.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!childNode.getNodeName().equalsIgnoreCase("mothballedUnit")) {
                LOGGER.error("Unknown node type not loaded in Automated Mothball nodes: {}", childNode.getNodeName());
                continue;
            }

            try {
                UUID unitId = UUID.fromString(childNode.getTextContent());
                mothballedUnits.add(unitId);
            } catch (IllegalArgumentException iae) {
                LOGGER.error("Invalid UUID: {}", childNode.getTextContent());
            }
        }

        LOGGER.info("Load Automated Mothball Nodes Complete!");
        return mothballedUnits;
    }

    private static void processSpecialAbilityNodes(Campaign retVal, Node wn, Version version) {
        LOGGER.info("Loading Special Ability Nodes from XML...");

        PersonnelOptions options = new PersonnelOptions();

        // TODO: make SpecialAbility a Campaign instance
        SpecialAbility.clearSPA();

        NodeList wList = wn.getChildNodes();

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("ability")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in Special Ability nodes: {}", wn2.getNodeName());
                continue;
            }
            SpecialAbility.generateInstanceFromCampaignXML(wn2, options, version);
        }

        LOGGER.info("Load Special Ability Nodes Complete!");
    }

    private static void processKillNodes(Campaign retVal, Node wn, Version version,
          List<LegacyMissionRelink> pendingMissionRelinks) {
        LOGGER.info("Loading Kill Nodes from XML...");

        NodeList wList = wn.getChildNodes();

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            } else if (!wn2.getNodeName().equalsIgnoreCase("kill")) {
                // Error condition of sorts!
                // Errr, what should we do here?
                LOGGER.error("Unknown node type not loaded in Kill nodes: {}", wn2.getNodeName());
                continue;
            }

            Kill kill = Kill.generateInstanceFromXML(wn2, version);
            if (kill != null) {
                retVal.importKill(kill);

                // Missions are now UUID-keyed; a kill that came in with a legacy integer mission id has had it dropped
                // by its own parse. Capture that raw legacy id here so it can be re-hooked to the converted contract
                // once every mission has been read (kills may appear before missions in the save).
                if (kill.getMissionId() == null) {
                    Integer legacyMissionId = intChildValue(wn2, "missionId");
                    if (legacyMissionId != null) {
                        pendingMissionRelinks.add(new LegacyMissionRelink(legacyMissionId, kill::setMissionId));
                    }
                }
            }
        }

        LOGGER.info("Load Kill Nodes Complete!");
    }

    /**
     * A legacy integer mission reference (from a kill, a combat team, etc.) pending re-hook to the converted contract's
     * new {@link UUID}. {@code apply} writes the resolved id back onto the owning object.
     */
    private record LegacyMissionRelink(int legacyMissionId, Consumer<UUID> apply) {}

    /**
     * Re-hooks objects that referenced a mission by its legacy integer id to the converted contract's new {@link UUID}.
     * Runs once the whole save is parsed, so it does not matter whether the referencing nodes or the missions were read
     * first. A reference whose old mission was not converted (e.g. its mission node was missing) is left unlinked.
     */
    private static void relinkLegacyMissions(final Campaign campaign, final Map<Integer, UUID> legacyMissionIdMap,
          final List<LegacyMissionRelink> pendingMissionRelinks) {
        // The turnover tracker holds its own legacy contract references (pending rolls and unresolved personnel), which
        // it stashed during its parse; resolve those too. It is absent from saves that never had one.
        final RetirementDefectionTracker turnoverTracker = campaign.getPlayerForce()
                                                                 .getHumanResources()
                                                                 .getRetirementDefectionTracker();
        final LegacyRelinkResult trackerResult = (turnoverTracker == null) ?
                                                       new LegacyRelinkResult(0, 0) :
                                                       turnoverTracker.relinkLegacyMissionIds(legacyMissionIdMap);

        int relinked = trackerResult.relinked();
        int total = trackerResult.attempted();

        for (final LegacyMissionRelink link : pendingMissionRelinks) {
            final UUID newMissionId = legacyMissionIdMap.get(link.legacyMissionId());
            if (newMissionId != null) {
                link.apply().accept(newMissionId);
                relinked++;
            }
        }
        total += pendingMissionRelinks.size();

        if (total > 0) {
            LOGGER.info("Re-hooked {} of {} legacy mission reference(s) to their converted contracts ({} had no match).",
                  relinked, total, total - relinked);
        }
    }

    /**
     * Resolves the player's chosen negotiator on every contract read from the save.
     *
     * <p>Contracts live inside {@code <info>}, which is parsed before the personnel roster is populated, so the codec
     * can only stash the negotiator's id while reading. This runs once the whole save is parsed and turns those ids
     * back into roster members. An id with no matching person (e.g. the negotiator was deleted) is left unresolved,
     * which the contract already tolerates - its negotiator is nullable.</p>
     */
    private static void resolvePlayerNegotiators(final Campaign campaign) {
        final PlayerForce playerForce = campaign.getPlayerForce();
        final ContractMarket contractMarket = playerForce.getContractMarket();

        final List<AbstractContract> contracts = new ArrayList<>(campaign.getContractHistoryAsMap().values());
        for (final ContractSearchType searchType : ContractSearchType.values()) {
            contracts.addAll(contractMarket.getContracts(searchType).values());
        }

        int resolved = 0;
        int total = 0;
        for (final AbstractContract contract : contracts) {
            final UUID negotiatorId = contract.getPendingPlayerNegotiatorId();
            if (negotiatorId == null) {
                continue;
            }
            total++;

            final Person negotiator = playerForce.getHumanResources().getPerson(negotiatorId);
            if (negotiator != null) {
                contract.setPlayerNegotiator(negotiator);
                resolved++;
            }
            contract.setPendingPlayerNegotiatorId(null);
        }

        if (total > 0) {
            LOGGER.info("Resolved {} of {} contract negotiator(s) to roster members ({} had no match).",
                  resolved, total, total - resolved);
        }
    }

    /**
     * Keeps an existing campaign on its original CamOps reputation instead of silently switching it to Chaos
     * Reputation.
     *
     * <p>{@link CampaignOption#USE_CHAOS_REPUTATION} defaults to {@code true} so that new campaigns start with Chaos
     * Reputation. A campaign that predates the option has no {@code useChaosReputation} tag in its save, so a plain
     * value read would silently return that default and flip the campaign over - resetting the force's reputation to
     * the starting score and skipping the retroactive-initialization prompt (which never fires on load). When the tag
     * is absent we therefore force the option off, preserving the campaign's existing reputation system. Saves that do
     * carry the tag (new-format saves) keep whatever value they stored.</p>
     *
     * @param campaignOptionsNode the {@code <campaignOptions>} element from the save
     * @param campaignOptions     the options just parsed from that element
     */
    static void preserveLegacyReputationForExistingCampaigns(Node campaignOptionsNode,
          CampaignOptions campaignOptions) {
        if (!hasChildElement(campaignOptionsNode, CampaignOption.USE_CHAOS_REPUTATION.xmlTag())) {
            campaignOptions.set(CampaignOption.USE_CHAOS_REPUTATION, false);
        }
    }

    /**
     * Carries the percent female and name generator faction over from older saves, which stored them in the
     * {@code <nameGen>} block of {@code <info>} rather than in the campaign options. That block is parsed first and
     * writes straight into the name and gender generators, so when the options lack their own tags we read the values
     * back from the generators.
     *
     * @param campaignOptionsNode the {@code <campaignOptions>} element from the save
     * @param campaignOptions     the options just parsed from that element
     *
     * @author Illiani
     * @since 0.51.01
     */
    static void preserveLegacyNameGenerationSettings(Node campaignOptionsNode, CampaignOptions campaignOptions) {
        if (!hasChildElement(campaignOptionsNode, CampaignOption.PERCENT_FEMALE.xmlTag())) {
            campaignOptions.set(CampaignOption.PERCENT_FEMALE, RandomGenderGenerator.getPercentFemale());
        }
        if (!hasChildElement(campaignOptionsNode, CampaignOption.NAME_GENERATOR_FACTION.xmlTag())) {
            campaignOptions.set(CampaignOption.NAME_GENERATOR_FACTION,
                  RandomNameGenerator.getInstance().getChosenFaction());
        }
    }

    /**
     * @return {@code true} if {@code parent} has a direct child element whose node name equals {@code tagName}. Used to
     *       distinguish "the save wrote this option" from "the option fell back to its default because the tag was
     *       absent" - which a plain value read cannot tell apart.
     */
    private static boolean hasChildElement(Node parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE && child.getNodeName().equals(tagName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Processes a custom unit in a campaign.
     *
     * @param retVal The {@see Campaign} being parsed.
     * @param wn     The current XML element representing a custom unit.
     *
     * @return A value indicating whether a new custom unit file was added to disk.
     */
    private static boolean processCustom(Campaign retVal, Node wn) {
        String sCustomsDir = "data" +
                                   File.separator +
                                   "mekfiles" +
                                   File.separator +
                                   "customs"; // TODO : Remove inline file path
        String sCustomsDirCampaign = sCustomsDir + File.separator + retVal.getPlayerForce().getName();
        File customsDir = new File(sCustomsDir);
        if (!customsDir.exists()) {
            if (!customsDir.mkdir()) {
                LOGGER.error("Failed to create directory {}, and therefore cannot save the unit.", sCustomsDir);
                return false;
            }
        }
        File customsDirCampaign = new File(sCustomsDirCampaign);
        if (!customsDirCampaign.exists()) {
            if (!customsDirCampaign.mkdir()) {
                LOGGER.error("Failed to create directory {}, and therefore cannot save the unit.", sCustomsDirCampaign);
                return false;
            }
        }

        NodeList wList = wn.getChildNodes();

        String name = null;
        String mtf = null;
        String blk = null;

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (wn2.getNodeName().equalsIgnoreCase("name")) {
                name = wn2.getTextContent().trim();
            } else if (wn2.getNodeName().equalsIgnoreCase("mtf")) {
                mtf = wn2.getTextContent();
            } else if (wn2.getNodeName().equalsIgnoreCase("blk")) {
                blk = wn2.getTextContent();
            }
        }

        if (StringUtils.isNotBlank(name)) {
            String ext;
            String contents;

            if (StringUtils.isNotBlank(mtf)) {
                ext = ".mtf";
                contents = mtf;
            } else if (StringUtils.isNotBlank(blk)) {
                ext = ".blk";
                contents = blk;
            } else {
                return false;
            }

            // If this file already exists then don't overwrite it, or we will end up with a
            // bunch of copies
            String safeName = MHQXMLUtility.escape(name);
            String fileName = sCustomsDir + File.separator + safeName + ext;
            String fileNameCampaign = sCustomsDirCampaign + File.separator + safeName + ext;

            // TODO : get a hash or something to validate and overwrite if we updated this
            if ((new File(fileName)).exists() || (new File(fileNameCampaign)).exists()) {
                return false;
            }

            if (tryWriteCustomToFile(fileNameCampaign, contents)) {
                retVal.addCustom(name);
                return true;
            }
        }

        return false;
    }

    private static boolean tryWriteCustomToFile(String fileName, String contents) {
        LOGGER.info("Writing custom unit from inline data to {}", fileName);

        try (OutputStream out = new FileOutputStream(fileName); PrintStream p = new PrintStream(out)) {

            p.println(contents);

            LOGGER.info("Wrote custom unit from inline data to: {}", fileName);

            return true;
        } catch (Exception ex) {
            LOGGER.error(ex, "Error writing custom unit from inline data to: {}", fileName);
            return false;
        }
    }

    /**
     * Loads a legacy {@code <missions>} node from a pre-migration save. Each {@code <mission>} child is converted to a
     * new {@link AbstractContract} via {@link LegacyContractConverter} and imported into the campaign, so old saves
     * keep their contracts once the legacy mission classes are removed.
     *
     * <p>The legacy integer mission id is recorded against the new contract's {@link UUID} in
     * {@code legacyMissionIdMap} so kills (and anything else that referenced a mission by its old integer id) can be
     * re-hooked to the converted contract once the whole save is parsed.</p>
     */
    private static void processLegacyMissionNodes(final Campaign campaign, final Node missionsNode,
          final Version version, final Map<Integer, UUID> legacyMissionIdMap) {
        LOGGER.info("Converting legacy mission nodes to contracts...");

        final NodeList missionNodes = missionsNode.getChildNodes();
        for (int i = 0; i < missionNodes.getLength(); i++) {
            final Node missionNode = missionNodes.item(i);
            if ((missionNode.getNodeType() != Node.ELEMENT_NODE)
                      || !missionNode.getNodeName().equalsIgnoreCase("mission")) {
                continue;
            }

            try {
                final Integer legacyId = intChildValue(missionNode, "id");
                final AbstractContract contract = LegacyContractConverter.convert(missionNode, campaign, version);
                campaign.importMission(contract);
                if (legacyId != null) {
                    legacyMissionIdMap.put(legacyId, contract.getId());
                }
            } catch (Exception ex) {
                LOGGER.error(ex, "Failed to convert a legacy mission node; it was skipped.");
            }
        }

        LOGGER.info("Legacy mission conversion complete.");
    }

    /**
     * Returns the integer value of a named direct child element of {@code parent}, or {@code null} when the child is
     * absent or its text is not an integer (e.g. a modern {@link UUID}).
     */
    private static @Nullable Integer intChildValue(final Node parent, final String childTag) {
        final NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            final Node child = children.item(i);
            if ((child.getNodeType() == Node.ELEMENT_NODE) && child.getNodeName().equalsIgnoreCase(childTag)) {
                try {
                    return Integer.valueOf(child.getTextContent().trim());
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    private static @Nullable String checkUnits(final Node wn) {
        LOGGER.info("Checking for missing entities...");

        List<String> unitList = new ArrayList<>();
        NodeList wList = wn.getChildNodes();

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < wList.getLength(); x++) {
            Node wn2 = wList.item(x);

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("unit")) {
                continue;
            }

            NodeList nl = wn2.getChildNodes();

            for (int y = 0; y < nl.getLength(); y++) {
                Node wn3 = nl.item(y);
                if (wn3.getNodeName().equalsIgnoreCase("entity")) {
                    try {
                        final Entity entity = MHQXMLUtility.parseSingleEntityMul((Element) wn3, null);
                        if (entity == null) {
                            String name = MHQXMLUtility.getEntityNameFromXmlString(wn3);
                            if (!unitList.contains(name)) {
                                unitList.add(name);
                            }
                        }
                    } catch (Exception ex) {
                        LOGGER.error("Could not read entity from XML", ex);
                    }
                }
            }
        }
        LOGGER.info("Finished checking for missing entities!");

        if (unitList.isEmpty()) {
            return null;
        } else {
            StringBuilder unitListString = new StringBuilder();
            for (String s : unitList) {
                unitListString.append('\n').append(s);
            }
            LOGGER.error("Could not load the following units: {}", unitListString);
            return unitListString.toString();
        }
    }

    private static void processUnitNodes(Campaign retVal, Node wn, Version version) {
        LOGGER.info("Loading Unit Nodes from XML...");

        // Walk the siblings rather than indexing getChildNodes(): each child's own NodeList can take this list's
        // shared Xerces cache, after which every getLength() and item(x) re-walks the list from the start, making
        // a large campaign's load quadratic in the number of units
        for (Node wn2 = wn.getFirstChild(); wn2 != null; wn2 = wn2.getNextSibling()) {

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("unit")) {
                LOGGER.error("Unknown node type not loaded in Unit nodes: {}", wn2.getNodeName());
                continue;
            }

            Unit u = Unit.generateInstanceFromXML(wn2, version, retVal);

            if (u != null) {
                retVal.importUnit(u);
            }
        }

        LOGGER.info("Load Unit Nodes Complete!");
    }

    private static void processPartNodes(Campaign retVal, Node wn, Version version) {
        LOGGER.info("Loading Part Nodes from XML...");

        // Walk the siblings rather than indexing getChildNodes(): each child's own NodeList can take this list's
        // shared Xerces cache, after which every getLength() and item(x) re-walks the list from the start, making
        // a large campaign's load quadratic in the number of parts
        List<Part> parts = new ArrayList<>();
        for (Node wn2 = wn.getFirstChild(); wn2 != null; wn2 = wn2.getNextSibling()) {

            // If it's not an element node, we ignore it.
            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn2.getNodeName().equalsIgnoreCase("part")) {
                LOGGER.error("Unknown node type not loaded in Part nodes: {} ", wn2.getNodeName());
                continue;
            }

            Part p = Part.generateInstanceFromXML(wn2, version);

            if (p != null) {
                parts.add(p);
            }
        }

        retVal.importParts(parts);

        LOGGER.info("Load Part Nodes Complete!");
    }

    private static void postProcessParts(Campaign retVal, Version version) {
        List<Part> removeParts = new ArrayList<>();
        postProcessWarehouse(retVal.getPlayerForce().getWarehouse(), retVal, removeParts);
        for (PlayerBase base : retVal.getCampaignLocationManager().getPlayerBases()) {
            postProcessWarehouse(base.getBaseWarehouse(), retVal, removeParts);
        }
        for (Part prt : removeParts) {
            LOGGER.debug("Removing part #{} {}", prt.getId(), prt.getName());
            prt.getWarehouse().removePart(prt);
        }
    }

    private static void processPartsInUse(Campaign retVal, Node wn, Version version) {
        NodeList wList = wn.getChildNodes();

        for (int i = 0; i < wList.getLength(); i++) {
            Node wn2 = wList.item(i);

            if (wn2.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (wn2.getNodeName().equalsIgnoreCase("ignoreMothBalled")) {
                retVal.getPlayerForce().setIgnoreMothballed(Boolean.parseBoolean(wn2.getTextContent()));
            } else if (wn2.getNodeName().equalsIgnoreCase("topUpWeekly")) {
                retVal.getPlayerForce().setTopUpWeekly(Boolean.parseBoolean(wn2.getTextContent()));
            } else if (wn2.getNodeName().equalsIgnoreCase("ignoreSparesUnderQuality")) {
                PartQuality ignoreQuality = PartQuality.valueOf(wn2.getTextContent());
                retVal.getPlayerForce().setIgnoreSparesUnderQuality(ignoreQuality);
            } else if (wn2.getNodeName().equalsIgnoreCase("partInUseMap")) {
                if (version.isHigherThan(new Version("0.50.07"))) { // <50.10 compatibility handler
                    retVal.setPartsInUseRequestedStockMap(
                          RequestedStockLevels.generateInstanceFromXML(wn2).getStockMap());
                }
            } else {
                LOGGER.error("Unknown node type not loaded in PartInUse nodes: {}", wn2.getNodeName());
            }
        }
    }

    /**
     * This will fixup unit-tech problems seen in some save games, such as techs having been double-assigned or being
     * assigned to mothballed units.
     */
    private void fixupUnitTechProblems(Campaign retVal) {
        // Cleanup problems with techs and units
        for (Person tech : retVal.getPlayerForce()
                                 .getHumanResources()
                                 .getTechs(retVal.getPlayerForce().allUnits(),
                                       retVal.getCampaignOptions(),
                                       retVal.getPlayerForce().isClanForce(),
                                       retVal.getLocalDate())) {
            for (Unit u : new ArrayList<>(tech.getTechUnits())) {
                String reason = null;
                String unitDesc = u.getId().toString();
                if (null == u.getTech()) {
                    reason = "was not referenced by unit";
                    u.setTech(tech);
                } else if (u.isMothballed()) {
                    reason = "referenced mothballed unit";
                    unitDesc = u.getName();
                    tech.removeTechUnit(u);
                } else if (u.getTech() != null && !tech.getId().equals(u.getTech().getId())) {
                    reason = String.format("referenced tech %s's maintained unit", u.getTech().getFullName());
                    unitDesc = u.getName();
                    tech.removeTechUnit(u);
                }
                if (null != reason) {
                    LOGGER.warn("Tech {} {} {} (fixed)", tech.getFullName(), reason, unitDesc);
                }
            }
        }
    }

    /**
     * Determines if the supplied part is a MASC from an older save. This means that it needs to be converted to an
     * actual MASC part.
     *
     * @param p The part to check.
     *
     * @return Whether it's an old MASC.
     */
    private static boolean isLegacyMASC(Part p) {
        return (p instanceof EquipmentPart equipmentPart) &&
                     !(p instanceof MASC) &&
                     (equipmentPart.getType() instanceof MiscType miscType) &&
                     miscType.hasFlag(MiscType.F_MASC);
    }

    /**
     * Determines if the supplied part is a "missing" MASC from an older save. This means that it needs to be converted
     * to an actual "missing" MASC part.
     *
     * @param p The part to check.
     *
     * @return Whether it's an old "missing" MASC.
     */
    private static boolean isLegacyMissingMASC(Part p) {
        return (p instanceof MissingEquipmentPart missingPart) &&
                     !(p instanceof MissingMASC) &&
                     (missingPart.getType() instanceof MiscType miscType) &&
                     miscType.hasFlag(MiscType.F_MASC);
    }

    private static void updatePlanetaryEventsFromXML(Node wn) {
        //TODO: we are no longer tracking planetary events from XML. We weren't allowing this
        // except by hand-editing the original code anyway since the planetary system XML reboot
        // so I think its time to retire this code. A future feature will allow players to add
        // planetary events that can be saved to the campaign file. But until that happens nothing
        // will actually happen here.
    }

    /**
     * Reads the release channel of the build that wrote a save from its root {@code campaign} element.
     *
     * @param campaignElement the save's root element
     *
     * @return the channel, or {@code null} for a save written by a development build or before channels were saved
     */
    public static @Nullable ReleaseChannel parseVersionChannel(Element campaignElement) {
        return ReleaseChannel.fromKey(campaignElement.getAttribute("channel"));
    }

    /**
     * Designed to create a campaign object from an input stream containing an XML structure.
     *
     * @return The created Campaign object, or null if there was a problem.
     *
     * @throws CampaignXmlParseException Thrown when there was a problem parsing the CPNX file
     * @throws NullEntityException       Thrown when an entity is referenced but cannot be loaded or found
     */
    public Campaign parse() throws CampaignXmlParseException, NullEntityException {
        return parse(() -> true);
    }

    /**
     * Reports unsupported Story Arc data once, before applying settings or extracting custom units.
     *
     * @param onStoryArc returns {@code false} to cancel an impending overwrite
     * @return the loaded campaign, or {@code null} if canceled
     */
    public @Nullable Campaign parse(BooleanSupplier onStoryArc) throws CampaignXmlParseException, NullEntityException {
        LOGGER.info("Starting load of campaign file from XML...");
        // Initialize variables.
        Campaign campaign = CampaignFactory.createCampaign();
        campaign.setGUI(app.getCampaigngui());

        // Legacy-save compatibility: maps a converted contract's old integer mission id to its new UUID, and collects
        // the objects (kills, combat teams) that referenced a mission by that old id, so they can be re-hooked once
        // everything is parsed.
        final Map<Integer, UUID> legacyMissionIdMap = new HashMap<>();
        final List<LegacyMissionRelink> pendingMissionRelinks = new ArrayList<>();

        Document xmlDoc;

        try {
            xmlDoc = MHQXMLUtility.parseDocument(is);
        } catch (Exception ex) {
            LOGGER.error("", ex);
            throw new CampaignXmlParseException(ex);
        }

        Element campaignEle = xmlDoc.getDocumentElement();
        NodeList nl = campaignEle.getChildNodes();

        // Get rid of empty text nodes and adjacent text nodes...
        // Stupid weird parsing of XML. At least this cleans it up.
        campaignEle.normalize();

        if (hasChildElement(campaignEle, "storyArc")) {
            LOGGER.warn("Ignoring unsupported Story Arc data. Saving this campaign will remove its Story Arc.");
            if (!onStoryArc.getAsBoolean()) {
                return null;
            }
        }

        final Version version = new Version(campaignEle.getAttribute("version"));
        if (version.is("0.0.0")) {
            throw new CampaignXmlParseException(String.format("Illegal version of %s failed to parse",
                  campaignEle.getAttribute("version")));
        }
        // Confirm the campaign version is compatible with the current MekHQ version. This function lives here so that
        // we don't attempt to load incompatible campaigns and risk running into errors that might prevent the player
        // from viewing this dialog
        new MilestoneUpgradePathDialog(app, campaign, version);

        // Assuming there is no upgrade path, we set version and continue parsing the campaign.
        campaign.setVersion(version);
        campaign.setVersionChannel(parseVersionChannel(campaignEle));

        // Indicates whether new units were written to disk while
        // loading the Campaign file. If so, we need to kick back off loading
        // all the unit data from disk.
        boolean reloadUnitData = false;

        // we need to iterate through three times, the first time to collect
        // any custom units that might not be written yet
        for (int x = 0; x < nl.getLength(); x++) {
            Node wn = nl.item(x);

            if (!wn.getParentNode().equals(campaignEle)) {
                continue;
            }

            int xc = wn.getNodeType();

            if (xc == Node.ELEMENT_NODE) {
                // This is what we really care about.
                // All the meat of our document is in this node type, at this
                // level.
                // Okay, so what element is it?
                String xn = wn.getNodeName();

                if (xn.equalsIgnoreCase("info")) { // This is needed so that the campaign name gets set in campaign
                    try {
                        processInfoNode(campaign, wn, version);
                    } catch (DOMException e) {
                        throw new CampaignXmlParseException(e);
                    }
                } else if (xn.equalsIgnoreCase("custom")) {
                    reloadUnitData |= processCustom(campaign, wn);
                } else if (xn.equalsIgnoreCase("campaignOptions")) {
                    CampaignOptions campaignOptions = CampaignOptionsUnmarshaller.generateCampaignOptionsFromXml(wn,
                          version);
                    preserveLegacyReputationForExistingCampaigns(wn, campaignOptions);
                    preserveLegacyNameGenerationSettings(wn, campaignOptions);
                    campaignOptions.applyGlobalSettings();
                    campaign.setCampaignOptions(campaignOptions);
                } else if (xn.equalsIgnoreCase("gameOptions")) {
                    campaign.getGameOptions().fillFromXML(wn.getChildNodes());
                } else if (xn.equalsIgnoreCase(PlanetarySystemCampaignXmlIO.XML_TAG)) {
                    processPlanetarySystemOverrides(campaign, wn);
                }
            }
            // If it's a text node or attribute or whatever at this level,
            // it's probably white-space.
            // We can safely ignore it even if it isn't, for now.
        }

        // Only reload unit data if we updated files on disk
        if (reloadUnitData) {
            MekSummaryCache.getInstance().loadMekData();
            // Custom files restored from older saves can still carry the UUID of the design they were refit from
            CustomUnitFileUUIDRepair.repairCustomUnitFiles();
        }

        // the second time to check for any null entities
        for (int x = 0; x < nl.getLength(); x++) {
            Node wn = nl.item(x);

            if (!wn.getParentNode().equals(campaignEle)) {
                continue;
            }

            int xc = wn.getNodeType();

            if (xc == Node.ELEMENT_NODE) {
                // This is what we really care about.
                // All the meat of our document is in this node type, at this
                // level.
                // Okay, so what element is it?
                String xn = wn.getNodeName();

                if (xn.equalsIgnoreCase("units")) {
                    String missingList = checkUnits(wn);
                    if ((missingList != null) && !reloadUnitData) {
                        // The unit cache is only scanned when MekHQ starts, so custom unit files added since then (for
                        // example copied into the user directory after an earlier failed load) are not in it yet.
                        // Rescan once before giving up on them.
                        LOGGER.info("Rescanning unit files for the missing units...");
                        MekSummaryCache.getInstance().loadMekData();
                        missingList = checkUnits(wn);
                    }
                    if (missingList != null) {
                        throw new NullEntityException(missingList);
                    }
                }
            }
            // If it's a text node or attribute or whatever at this level,
            // it's probably white-space.
            // We can safely ignore it even if it isn't, for now.
        }

        boolean foundUnitMarket = false;

        // Saves made in 0.51.00 do not have a <location> but will have a <locations> with a single item.
        boolean foundMainForceLocation = false;

        // Pending travel references persons, units, parts, and bases, so it is resolved after those are all loaded.
        Node pendingTravelNode = null;

        // Okay, lets iterate through the children, eh?
        for (int x = 0; x < nl.getLength(); x++) {
            Node workingNode = nl.item(x);

            if (!workingNode.getParentNode().equals(campaignEle)) {
                continue;
            }

            int xc = workingNode.getNodeType();

            if (xc == Node.ELEMENT_NODE) {
                // This is what we really care about.
                // All the meat of our document is in this node type, at this level.
                // Okay, so what element is it?
                String nodeName = workingNode.getNodeName();

                if (nodeName.equalsIgnoreCase("pastVersions")) {
                    processPastVersionNodes(campaign, workingNode);
                } else if (nodeName.equalsIgnoreCase("randomSkillPreferences")) {
                    campaign.setRandomSkillPreferences(RandomSkillPreferences.generateRandomSkillPreferencesFromXml(
                          workingNode,
                          version));
                } else if (nodeName.equalsIgnoreCase("humanResources")) {
                    ForceHumanResources humanResources = ForceHumanResources.loadFromXML(workingNode,
                          campaign,
                          version);
                    campaign.getPlayerForce().setHumanResources(humanResources);
                } else if (nodeName.equalsIgnoreCase("roleplay")) {
                    campaign.setRoleplay(Roleplay.generateInstanceFromXML(workingNode));
                } else if (nodeName.equalsIgnoreCase("trainingPresets")) {
                    campaign.setTrainingPresets(TrainingPresets.generateInstanceFromXML(workingNode,
                          campaign.getCampaignOptions()));
                } else if (nodeName.equalsIgnoreCase("parts")) {
                    processPartNodes(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("personnel")) {
                    // backward compat: old save without <humanResources> wrapper
                    // TODO: Make this depending on campaign options
                    // TODO: hoist registerAll out of this
                    InjuryTypes.registerAll();
                    processPersonnelNodes(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("units")) {
                    processUnitNodes(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("missions")) {
                    processLegacyMissionNodes(campaign, workingNode, version, legacyMissionIdMap);
                } else if (nodeName.equalsIgnoreCase("forces")) {
                    processForces(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("formations")) {
                    processFormations(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("finances")) {
                    processFinances(campaign, workingNode);
                } else if (nodeName.equalsIgnoreCase("locations")) {
                    processLocations(campaign, workingNode);
                } else if (nodeName.equalsIgnoreCase("playerBases")) {
                    processPlayerBaseNodes(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("pendingTravel")) {
                    pendingTravelNode = workingNode;
                } else if (nodeName.equalsIgnoreCase("location")) {
                    // Campaign's current location — written as a top-level tag in new saves;
                    // same tag was used as the only location entry in pre-<locations>-list saves.
                    campaign.setLocation(CurrentLocation.generateInstanceFromXML(workingNode, campaign));
                    foundMainForceLocation = true;
                } else if (nodeName.equalsIgnoreCase("locationNodeChildren")) {
                    LocationNode.reconnectChildren(workingNode, campaign);
                } else if (nodeName.equalsIgnoreCase("isAvoidingEmptySystems")) {
                    campaign.getPlayerForce()
                          .setIsAvoidingEmptySystems(Boolean.parseBoolean(workingNode.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("skillTypes")) {
                    processSkillTypeNodes(workingNode, version);
                } else if (nodeName.equalsIgnoreCase("specialAbilities")) {
                    processSpecialAbilityNodes(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("kills")) {
                    processKillNodes(campaign, workingNode, version, pendingMissionRelinks);
                } else if (nodeName.equalsIgnoreCase("shoppingList")) {
                    ForceShoppingList sl = ForceShoppingList.generateInstanceFromXML(workingNode, campaign, version);
                    campaign.getPlayerForce().setShoppingList(sl);
                } else if (nodeName.equalsIgnoreCase("unitMarket")) {
                    // Windchild: implicit DEPENDS ON to the <campaignOptions> nodes
                    campaign.setUnitMarket(campaign.getCampaignOptions().get(CampaignOption.UNIT_MARKET_METHOD).getUnitMarket());
                    campaign.getUnitMarket().fillFromXML(workingNode, campaign, version);
                    foundUnitMarket = true;
                } else if (nodeName.equalsIgnoreCase("lances") || nodeName.equalsIgnoreCase("combatTeams")) {
                    processCombatTeamNodes(campaign, workingNode, pendingMissionRelinks);
                } else if (nodeName.equalsIgnoreCase("retirementDefectionTracker")) {
                    RetirementDefectionTracker rdt = RetirementDefectionTracker.generateInstanceFromXML(
                          workingNode,
                          campaign);
                    campaign.getPlayerForce().getHumanResources().setRetirementDefectionTracker(rdt);
                } else if (nodeName.equalsIgnoreCase("personnelWhoAdvancedInXP")) {
                    List<Person> personnelWhoAdvancedInXP = processPersonnelWhoAdvancedInXP(workingNode, campaign);
                    campaign.getPlayerForce().getHumanResources().setPersonnelWhoAdvancedInXP(personnelWhoAdvancedInXP);
                } else if (nodeName.equalsIgnoreCase("automatedMothballUnits")) {
                    List<UUID> automatedMothballUnits = processAutomatedMothballNodes(workingNode);
                    campaign.getPlayerForce().getForceDetachment().setAutomatedMothballUnits(automatedMothballUnits);
                } else if (nodeName.equalsIgnoreCase("autoResolveBehaviorSettings")) {
                    campaign.setAutoResolveBehaviorSettings(firstNonNull(BehaviorSettingsFactory.getInstance()
                                                                               .getBehavior(workingNode.getTextContent()),
                          BehaviorSettingsFactory.getInstance().DEFAULT_BEHAVIOR));
                } else if (nodeName.equalsIgnoreCase("customPlanetaryEvents")) {
                    //TODO: deal with this
                    updatePlanetaryEventsFromXML(workingNode);
                } else if (nodeName.equalsIgnoreCase("partsInUse")) {
                    processPartsInUse(campaign, workingNode, version);
                } else if (nodeName.equalsIgnoreCase("temporaryPrisonerCapacity")) {
                    int temporaryPrisonerCapacity = parseInt(workingNode.getTextContent().trim());
                    campaign.getPlayerForce().setTemporaryPrisonerCapacity(temporaryPrisonerCapacity);
                } else if (nodeName.equalsIgnoreCase("processProcurement")) {
                    campaign.setProcessProcurement(Boolean.parseBoolean(workingNode.getTextContent().trim()));
                }
            }
            // If it's a text node or attribute or whatever at this level,
            // it's probably white-space.
            // We can safely ignore it even if it isn't, for now.
        }

        // Okay, after we've gone through all the nodes and constructed the
        // Campaign object...
        final CampaignOptions options = campaign.getCampaignOptions();

        // We need to do a post-process pass to restore a number of references.
        // Fix any Person ID References
        PersonIdReference.fixPersonIdReferences(campaign);

        // Fixup any ghost kills
        cleanupGhostKills(campaign);

        // Update the Personnel Modules
        final AbstractDivorce divorce = options.get(CampaignOption.RANDOM_DIVORCE_METHOD).getMethod(options);
        campaign.getPlayerForce().getHumanResources().setDivorce(divorce);
        final AbstractMarriage marriage = options.get(CampaignOption.RANDOM_MARRIAGE_METHOD).getMethod(options);
        campaign.getPlayerForce().getHumanResources().setMarriage(marriage);
        final AbstractProcreation procreation = options.get(CampaignOption.RANDOM_PROCREATION_METHOD).getMethod(options);
        campaign.getPlayerForce().getHumanResources().setProcreation(procreation);

        long timestamp = System.currentTimeMillis();

        // loop through forces to set force id
        for (Formation f : campaign.getPlayerForce().getAllFormations()) {
            Scenario s = campaign.getScenario(f.getScenarioId());
            if (null != s && (null == f.getParentFormation() || !f.getParentFormation().isDeployed())) {
                s.addForces(f.getId());
            }
            // some units may need force id set for backwards compatibility
            // some may also need scenario id set
            for (UUID uid : f.getUnits()) {
                Unit u = campaign.getUnit(uid);
                if (null != u) {
                    u.setFormationId(f.getId());
                    // A unit away from the main force stayed behind when its formation deployed.
                    if (f.isDeployed() && !LocationUtils.isAwayFromMainForce(u, campaign)) {
                        u.setScenarioId(f.getScenarioId());
                    }
                }
            }
        }

        // determine if we've missed any lances and add those back into the campaign
        if (options.isUseStratCon()) {
            Hashtable<Integer, CombatTeam> lances = campaign.getPlayerForce().getCombatTeamsAsMap(campaign);
            for (Formation f : campaign.getPlayerForce().getAllFormations()) {
                if (!f.getUnits().isEmpty() && (null == lances.get(f.getId()))) {
                    lances.put(f.getId(), new CombatTeam(f.getId(), campaign));
                    LOGGER.warn("Added missing Lance {} to AtB list", f.getName());
                }
            }
        }

        LOGGER.info("[Campaign Load] Force IDs set in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // Process parts...
        // Note: Units must have their Entities set prior to reaching this point!
        postProcessParts(campaign, version);
        rehomeBaseHangarUnitParts(campaign);
        cleanWithdrawnInfernoSrmStock(campaign);

        LOGGER.info("[Campaign Load] Parts processed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        LOGGER.info("[Campaign Load] Rank references fixed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // Okay, Units, need their pilot references fixed.
        campaign.getPlayerForce().allUnits().forEach(unit -> {
            // Also, the unit should have its campaign set.
            unit.setCampaign(campaign);
            unit.fixReferences(campaign);

            if (null != unit.getRefit()) {
                unit.getRefit().fixReferences(campaign);

                unit.getRefit().reCalc();
                if (!unit.getRefit().isCustomJob() && !unit.getRefit().kitFound()) {
                    campaign.getPlayerForce().getShoppingList().addShoppingItemWithoutChecking(unit.getRefit());
                }
            }

            // lets make sure the force id set actually corresponds to a force
            // TODO: we have some reports of force id relics - need to fix
            if ((unit.getFormationId() > 0)) {
                int id = unit.getFormationId();
                if (campaign.getPlayerForce().getFormation(id) == null) {
                    unit.setFormationId(FORMATION_NONE);
                }
            }

            // It's annoying to have to do this, but this helps to ensure
            // that equipment numbers correspond to the right parts - its
            // possible that these might have changed if changes were made to
            // the ordering of equipment in the underlying data file for the unit.
            // We're not checking for refit here.
            WithdrawnInfernoSrmAmmoCleanup.cleanUnit(unit);
            final EquipmentUnscrambler unscrambler = EquipmentUnscrambler.create(unit);
            final EquipmentUnscramblerResult result = unscrambler.unscramble();
            if (!result.succeeded()) {
                LOGGER.warn(result.getMessage());
            }

            // some units might need to be assigned to scenarios
            Scenario s = campaign.getScenario(unit.getScenarioId());
            if (null != s) {
                // most units will be properly assigned through their
                // force, so check to make sure they aren't already here
                if (!s.isAssigned(unit, campaign)) {
                    s.addUnit(unit.getId());
                }
            }

            //Update the campaign transport availability if this is transport.
            //If it's empty we should be able to just ignore it
            for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
                if (unit.hasTransportedUnits(campaignTransportType)) {
                    campaign.updateTransportInTransports(campaignTransportType, unit);
                }
            }
        });

        LOGGER.info("[Campaign Load] Pilot references fixed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // Fix campaign references for units in base hangars.
        // These units are NOT in campaign.getHangar(), so the loop above skips them.
        // They need setCampaign() and fixReferences() just like main-force units.
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            base.getBaseHangar().forEachUnit(unit -> initializeBaseUnit(unit, campaign));
        }

        LOGGER.info("[Campaign Load] Base hangar references fixed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        boolean skipAllDeprecationChecks = false;
        boolean refundAllDeprecatedSkills = false;
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            // skill types might need resetting
            person.resetSkillTypes();

            // Seeing as we're already looping through all personnel, we might as well have the deprecation checks
            // here, too.
            if (!DEPRECATED_SKILLS.isEmpty() && !skipAllDeprecationChecks) {
                // This checks to ensure the character doesn't have any Deprecated skills.
                SkillDeprecationTool deprecationTool = new SkillDeprecationTool(campaign,
                      person,
                      refundAllDeprecatedSkills);
                skipAllDeprecationChecks = deprecationTool.isSkipAll();
                refundAllDeprecatedSkills = deprecationTool.isRefundAll();
            }

            // Self-correct any invalid personnel statuses (handles <50.05 campaigns)
            // Any characters with invalid statuses will have their status set to 'Active'
            if (person.getPrisonerStatus().isCurrentPrisoner()) {
                statusValidator(campaign, person, true);
            }

            // <50.10 compatibility handler
            LocalDate today = campaign.getLocalDate();
            if (Person.updateSkillsForVehicleProfessions(today, person, person.getPrimaryRole(), true) ||
                      Person.updateSkillsForVehicleProfessions(today, person, person.getSecondaryRole(), false)) {
                String report = getFormattedTextAt(RESOURCE_BUNDLE, "vehicleProfessionSkillChange",
                      spanOpeningWithCustomColor(getWarningColor()),
                      CLOSING_SPAN_TAG,
                      person.getHyperlinkedFullTitle());
                campaign.addReport(GENERAL, report);
            }

            // This resolves a bug squashed in 2025 (50.03) but lurked in our codebase potentially as far back as
            // 2014. The next two handlers should never be removed. It makes a good place to add missing skills, in
            // the event we change the skill requirements for a role.
            resolveRolePerformability(person, campaign);
        }

        // Units kept at a base need their C3 ids and crews put right too
        for (Unit unit : campaign.getAllUnits()) {
            // Some units have been incorrectly assigned a null C3UUID as a string. This
            // should
            // correct that by setting a new C3UUID
            if ((unit.getEntity().hasC3() || unit.getEntity().hasC3i() || unit.getEntity().hasNavalC3()) &&
                      (unit.getEntity().getC3UUIDAsString() == null ||
                             unit.getEntity().getC3UUIDAsString().equals("null"))) {
                unit.getEntity().setC3UUID();
                unit.getEntity().setC3NetIdSelf();
            }

            // This needs to be down here so that it can factor in any changes made to personnel prior to this point.
            unit.resetPilotAndEntity();
        }
        campaign.getPlayerForce().refreshNetworks(campaign.getGame());

        LOGGER.info("[Campaign Load] C3 networks refreshed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // This removes the risk of having forces with invalid leadership getting locked in
        for (Formation formation : campaign.getPlayerForce().getAllFormations()) {
            formation.updateCommander(campaign);
        }

        // ok, once we are sure that campaign has been set for all units, we can
        // now go through and initializeParts and run diagnostics. Units kept at a base are checked the same way.
        List<Unit> removeUnits = new ArrayList<>();
        for (Unit unit : campaign.getAllUnits()) {
            // just in case parts are missing (i.e. because they weren't tracked
            // in previous versions). Must be true so that any parts initializeParts creates are registered with the
            // quartermaster and assigned real ids. Otherwise, they'll break on the next load.
            unit.initializeParts(true);
            unit.runDiagnostic(false);
            if (!unit.isRepairable()) {
                if (!unit.hasSalvageableParts()) {
                    // we shouldn't get here but some units seem to stick around
                    // for some reason
                    removeUnits.add(unit);
                } else {
                    unit.setSalvage(true);
                }
            }

            List<String> reports = unit.checkForOverCrewing();
            for (String report : reports) {
                campaign.addReport(GENERAL, report);
            }
        }

        for (Unit unit : removeUnits) {
            campaign.removeUnit(unit.getId());
        }

        // Units an older version left with duplicate or scattered parts, at a base or after a move, are put right
        UnitPartsRepair.repair(campaign);

        // Spares reserved by tasks on units that have since left the campaign are freed
        ReservedSpares.releaseOrphanedReservations(campaign);

        // Spare support vehicle armor an older version kept as plain armor is sold, as nothing can use it now
        PlainBarArmorSale.sellPlainBarArmor(campaign);

        // Parts an older version ordered ahead for a refit at the old design's weight get the new design's weight
        RefitOrderedWeightRepair.repair(campaign);

        LOGGER.info("[Campaign Load] Units initialized in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            person.fixReferences(campaign);
        }

        // Crew lists an older version left holding people who had since left the unit are put right
        UnitCrewRepair.repair(campaign);

        LOGGER.info("[Campaign Load] Personnel initialized in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        campaign.reloadNews();

        LOGGER.info("[Campaign Load] News loaded in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        if (!foundUnitMarket) {
            campaign.setUnitMarket(campaign.getCampaignOptions().get(CampaignOption.UNIT_MARKET_METHOD).getUnitMarket());
        }

        if (null == campaign.getPlayerForce().getHumanResources().getRetirementDefectionTracker()) {
            RetirementDefectionTracker rdt = new RetirementDefectionTracker();
            campaign.getPlayerForce().getHumanResources().setRetirementDefectionTracker(rdt);
        }

        if (campaign.getCampaignOptions().isUseStratCon()) {
            campaign.setHasActiveContract();
            campaign.setAtBConfig(AtBConfiguration.loadFromXml());
        }

        // Sanity Checks
        fixupUnitTechProblems(campaign);

        // unload any ammo bins in the warehouse
        List<AmmoBin> binsToUnload = new ArrayList<>();
        //TODO: This won't work once we support multiple warehouse. Method separated from getWarehouse() for future
        campaign.getPlayerForce().getWarehouse().forEachSparePart(prt -> {
            if (prt instanceof AmmoBin && !prt.isReservedForRefit() && ((AmmoBin) prt).getShotsNeeded() == 0) {
                binsToUnload.add((AmmoBin) prt);
            }
        });
        for (AmmoBin bin : binsToUnload) {
            bin.unload();
        }

        LOGGER.info("[Campaign Load] Ammo bins cleared in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // Check all parts that are reserved for refit and if the refit id unit
        // is not refitting or is gone then un-reserve
        //TODO: This won't work once we support multiple warehouse. Method separated from getWarehouse() for future
        for (Part part : campaign.getPlayerForce().getWarehouse().getParts()) {
            if (part.isReservedForRefit()) {
                Unit u = part.getRefitUnit();
                if ((null == u) || !u.isRefitting()) {
                    part.setRefitUnit(null);
                }
            }
        }

        LOGGER.info("[Campaign Load] Reserved refit parts fixed in {}ms", System.currentTimeMillis() - timestamp);
        timestamp = System.currentTimeMillis();

        // Build a new, clean warehouse from the current parts
        LocalWarehouse warehouse = new LocalWarehouse();
        // Only spares merge, and only into spares, but every merge scans the whole warehouse for a match. Adding the
        // spares first, in their usual order, keeps each scan to the spares added so far instead of every part fitted
        // to a unit as well, which on a large campaign cut minutes of quadratic work from loading. The fitted parts
        // are added afterwards, where they never merge.
        List<Part> partsInMergeOrder = new ArrayList<>();
        List<Part> fittedParts = new ArrayList<>();
        //TODO: This won't work once we support multiple warehouse. Method separated from getWarehouse() for future
        for (Part part : campaign.getPlayerForce().getWarehouse().getParts()) {
            if (part.isSpare()) {
                partsInMergeOrder.add(part);
            } else {
                fittedParts.add(part);
            }
        }
        partsInMergeOrder.addAll(fittedParts);
        for (Part part : partsInMergeOrder) {
            // Remove empty AmmoStorage entries that shouldn't exist (see #7414)
            if (part instanceof AmmoStorage ammoStorage && ammoStorage.getShots() <= 0 && part.isSpare()) {
                LOGGER.info("Discarding empty AmmoStorage: {}", part.getName());
                continue;
            }

            // < 50.08 compatibility handler
            if (part instanceof SVArmor svArmor) {
                final int PROHIBITED_BAR_RATING = 0;

                int bar = svArmor.getBAR();
                if (bar == PROHIBITED_BAR_RATING) {
                    LOGGER.info("Discarding untracked BAR 0 armor");
                    continue;
                }
            }

            warehouse.addPart(part, true);
        }

        // This will have aggregated all the possible spare parts together
        campaign.getPlayerForce().setWarehouse(warehouse);

        LOGGER.info("[Campaign Load] Warehouse cleaned up in {}ms", System.currentTimeMillis() - timestamp);

        // this is used to handle characters from pre-50.01 campaigns
        campaign.getPlayerForce()
              .getHumanResources()
              .getPersonnel()
              .stream().filter(person -> person.getJoinedCampaign() == null).forEach(person -> {
                  if (person.getRecruitment() != null) {
                      person.setJoinedCampaign(person.getRecruitment());
                      LOGGER.info(
                            "{} doesn't have a date recorded showing when they joined the campaign. Using recruitment date.",
                            person.getFullTitle());
                  } else {
                      person.setJoinedCampaign(campaign.getLocalDate());
                      LOGGER.info("{} doesn't have a date recorded showing when they joined the campaign. Using current date.",
                            person.getFullTitle());
                  }
              });

        // Reset Random Death to match current campaign options
        campaign.resetRandomDeath();

        // Fix sexual preferences
        if (version.isLowerThan(new Version("0.50.10"))) {
            correctSexualPreferencesForCurrentSpouse(campaign.getPlayerForce().getHumanResources().getPersonnel());
        }

        migrateDerivedImplantProsthetics(campaign, version);

        // Reconnect persons to the main-force personnel node. Skip persons already placed by
        // processPlayerBaseNodes or reconnectChildren (base / travel / campus persons).
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            if (!person.isParented()) {
                person.setParent(campaign.getPlayerForce().getPersonnel());
            }
        }


        // Backward compat: Saves prior to 0.51.00 will have a single <location> tag, like we do now.
        // However, saves from 0.51.00 will not have a location tag, but will have a <locations> tag with only
        // one item. If we didn't find an explicit main force location, use that one. To check for this, if we didn't
        // find a main force location, check if we have more than one location in our list (by default,
        // will set and add a location to Campaign during the constructor.
        if ((!foundMainForceLocation) && (campaign.getCampaignLocationManager().getLocations().size() > 1)) {
            // Remove the location that was set by default, then use a valid location out of our locations list.
            campaign.getCampaignLocationManager().removeLocation(campaign.getPlayerForce()
                                                                       .getForceDetachment()
                                                                       .getCurrentLocation());
            campaign.getCampaignLocationManager().getLocations().stream()
                  .filter(loc -> loc instanceof CurrentLocation)
                  .findFirst()
                  .ifPresent(campaign::setLocation);
        }

        if (pendingTravelNode != null) {
            processPendingTravel(campaign, pendingTravelNode);
        }

        migrateLegacyEducationTravel(campaign);
        reconnectPersonsToTravelLocations(campaign);
        // Older versions kept transport links between units at different places; now everyone is placed, release them
        TransportLinksAcrossPlaces.release(campaign, campaign.getAllUnits());
        relinkLegacyMissions(campaign, legacyMissionIdMap, pendingMissionRelinks);
        resolvePlayerNegotiators(campaign);
        // Settle the remaining balance of any legacy contracts closed out on load; deferred to here so the force is
        // populated and the campaign's contract base can be computed.
        LegacyContractConverter.settlePendingLegacyContracts(campaign);
        // Free any forces stranded on the scenarios of contracts whose completion was interrupted in earlier versions.
        MissionCompletionManager.releaseCompletedContractDeployments(campaign);
        // Has to come after everyone has been reconnected to their location, so nobody is reconnected after removal
        removeDeadPrisoners(campaign);
        // Older saves kept the AsTech time left; now everyone is placed, it can be turned back into the time spent today
        campaign.getPlayerForce().getHumanResources().settleSavedAsTechTime(campaign);
        // Sectors saved while supply could still come in by road from beyond the sector may leave a side with
        // facilities but nowhere on the map for their supply to start from; give each such side a source.
        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);
        LOGGER.info("Load of campaign file complete!");

        return campaign;
    }

    private static void resolveRolePerformability(Person person, Campaign campaign) {
        LocalDate today = campaign.getLocalDate();
        resolveRolePerformability(person, campaign, today, person.getPrimaryRole(), true);
        resolveRolePerformability(person, campaign, today, person.getSecondaryRole(), false);
    }

    private static void resolveRolePerformability(Person person, Campaign campaign, LocalDate today, PersonnelRole role,
          boolean primary) {
        if (person.canPerformRole(today, role, primary)) {
            return;
        }

        // <51.01 compatibility handler
        if (role == PersonnelRole.PROTOMEK_PILOT) {
            Skill skill = person.getSkill(SkillType.S_GUN_PROTO);
            if (skill != null) {
                person.addSkill(
                      SkillType.S_PILOT_PROTO,
                      skill.getLevel(),
                      skill.getBonus()
                );
                return;
            }
        }

        if (primary) {
            reportInvalidProfession(person, campaign, "ineligibleForPrimaryRole", person.getPrimaryRole());
            person.setPrimaryRole(today, PersonnelRole.NONE);
        } else {
            reportInvalidProfession(person, campaign, "ineligibleForSecondaryRole", person.getSecondaryRole());
            person.setSecondaryRole(PersonnelRole.NONE);
        }
    }

    private static void reportInvalidProfession(Person person, Campaign campaign, String key, PersonnelRole role) {
        campaign.addReport(GENERAL, getFormattedTextAt(RESOURCE_BUNDLE, key,
              spanOpeningWithCustomColor(getWarningColor()),
              CLOSING_SPAN_TAG,
              person.getHyperlinkedFullTitle(),
              role));
    }

    //region Migration Methods
    //region Ancestry Migration

    // endregion Ancestry Migration
    // endregion Migration Methods
}
