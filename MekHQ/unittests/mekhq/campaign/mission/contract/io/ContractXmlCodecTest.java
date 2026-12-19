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
package mekhq.campaign.mission.contract.io;

import static mekhq.campaign.mission.contract.io.ContractXmlCodec.CONTRACT_TAG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import megamek.Version;
import megamek.client.ui.util.PlayerColour;
import megamek.common.enums.SkillLevel;
import megamek.common.equipment.EquipmentType;
import megamek.common.icons.Camouflage;
import mekhq.campaign.Campaign;
import mekhq.campaign.enums.DragoonRating;
import mekhq.campaign.finances.Money;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.ChaosActOfPiracy;
import mekhq.campaign.mission.contract.ChaosContract;
import mekhq.campaign.mission.contract.ChaosGameWorlds;
import mekhq.campaign.mission.contract.ShellContract;
import mekhq.campaign.mission.contract.contractData.*;
import mekhq.campaign.mission.contract.contractGeneration.ChaosEmployerType;
import mekhq.campaign.mission.contract.contractGeneration.negotiationsAndNPCs.TermFunding;
import mekhq.campaign.mission.contract.utilities.ShellContractFactory;
import mekhq.campaign.mission.contract.utilities.ShellContractFactory.ShellContractDetails;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import testUtilities.MHQTestUtilities;

/**
 * Save/load tests for {@link ContractXmlCodec}.
 *
 * <p>A corrupted contract silently breaks a player's campaign, so this exercises the codec in both directions: every
 * populated field must survive a write, and a second write of the reloaded contract must be byte-identical to the
 * first. That idempotency check is what catches a field the writer emits but the reader ignores - the failure mode a
 * per-field assertion list misses whenever someone adds a field and forgets the test.</p>
 *
 * <p>The nested {@code Person} negotiators and the StratCon campaign state marshal themselves and are covered by
 * their own tests; the concern here is the contract's own state and the reader's tolerance of malformed input.</p>
 */
class ContractXmlCodecTest {
    /** Any version at or above the current release; keeps the version-gated compatibility branches dormant. */
    private static final Version VERSION = new Version(999, 0, 0);

    private static final LocalDate START = LocalDate.of(3051, 3, 4);

    private Campaign campaign;

    @BeforeAll
    static void initSingletons() {
        EquipmentType.initializeTypes();
    }

    @BeforeEach
    void setUp() {
        campaign = MHQTestUtilities.getTestCampaign();
    }

    /**
     * A contract with every codec-visible field set to a non-default value, so a field the writer or reader drops shows
     * up as a difference rather than coinciding with the default.
     */
    private static AbstractContract fullyPopulatedContract() {
        AbstractContract contract = new ChaosContract();
        contract.setContractId(UUID.fromString("11111111-2222-3333-4444-555555555555"));
        contract.setContractName("Operation Sundowner");
        contract.setNameOperationCodename(true);
        contract.setDescription("A punitive raid into the Periphery.");
        contract.setScale(4);
        contract.setTrackCount(2);
        contract.setNature(ContractNature.PROVING_GROUND);
        contract.setSharesPercent(45);
        contract.setStatus(MissionStatus.ACTIVE);
        contract.setMandatedCompletionStatus(MissionStatus.PARTIAL);
        contract.setSalvagedByUnitValue(Money.of(1_250_000));
        contract.setSalvagedByEmployerValue(Money.of(750_000));
        contract.setRequiredVictoryPoints(9);
        // A non-empty scenario schedule so the codec's scenarioSchedule tag is exercised by the round-trip and
        // idempotency checks; the six per-month entries sum to the track count, matching a six-month contract.
        contract.setScenarioSchedule(List.of(0, 1, 0, 1, 0, 0));

        contract.setEmployerData(new EmployerData(ChaosEmployerType.LOCAL_PLANETARY_GOVERNMENT,
              "LA",
              "LA",
              "CS",
              "Lyran Alliance",
              null,
              null,
              SkillLevel.VETERAN,
              DragoonRating.DRAGOON_A.getRating(),
              new Camouflage(Camouflage.COLOUR_CAMOUFLAGE, "Blue"),
              PlayerColour.BLUE));
        contract.setEnemyData(new EnemyData("DC",
              "MERC",
              "Draconis Combine",
              SkillLevel.ELITE,
              DragoonRating.DRAGOON_B.getRating(),
              null,
              new Camouflage(Camouflage.COLOUR_CAMOUFLAGE, "Red"),
              PlayerColour.RED,
              false));
        contract.setContractTerms(new ContractTermsData(ChaosContractStepsTable.STEP_NINE,
              ChaosContractStepsTable.STEP_THREE,
              ChaosContractStepsTable.STEP_FIVE,
              ChaosContractStepsTable.STEP_SEVEN,
              ChaosContractStepsTable.STEP_ELEVEN));
        contract.setObjectiveData(new ContractObjectiveData(ContractObjectiveType.OBJECTIVE_RAID,
              ContractObjectiveType.GARRISON_DUTY));
        contract.setContractFinanceData(new ContractFinanceData(Money.of(2_000_000),
              Money.of(500_000),
              Money.of(125_000)));
        contract.setScheduleData(new ContractScheduleData(START, START.plusMonths(6), 6));
        contract.setSystemsTargetData(new SystemsTargetData("Galatea", "Galatea 3"));
        contract.setRentedFacilitiesData(new RentedFacilitiesData(8, 3, 5));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING, true, Money.of(90_000)));
        contract.setNegotiationData(new NegotiationData(3,
              1,
              2,
              4,
              5,
              6,
              7,
              8,
              // Canonical clause order - pay, support, transport, salvage, command - with empty clauses kept in
              // place so their positions survive the round trip.
              List.of(List.of(TermFunding.REPUTATION),
                    List.of(),
                    List.of(TermFunding.REPUTATION, TermFunding.REPUTATION),
                    List.of(),
                    List.of())));
        return contract;
    }

    // region round trip

    @Test
    void fullyPopulatedContractSurvivesARoundTrip() throws Exception {
        AbstractContract original = fullyPopulatedContract();

        AbstractContract reloaded = reparse(write(original));

        assertNotNull(reloaded);
        assertCoreFieldsEqual(original, reloaded);
    }

    /**
     * Writing the reloaded contract must reproduce the original document exactly. Any field the writer emits but the
     * reader drops disappears on the second pass, so this catches gaps no hand-maintained assertion list would.
     */
    @Test
    void writingAReloadedContractReproducesTheOriginalDocument() throws Exception {
        String firstPass = write(fullyPopulatedContract());

        String secondPass = write(reparse(firstPass));

        assertEquals(firstPass, secondPass, "load -> save must be idempotent; a differing tag is a dropped field");
    }

    @Test
    void freshlyConstructedContractSurvivesARoundTrip() throws Exception {
        AbstractContract contract = new ChaosContract();
        contract.setScheduleData(new ContractScheduleData(null, null, 0));

        AbstractContract reloaded = reparse(write(contract));

        assertNotNull(reloaded, "a contract carrying almost nothing must still parse");
        assertNull(reloaded.getStartDate());
        assertEquals(ContractMoraleLevel.STALEMATE, reloaded.getMoraleLevel());
    }

    @Test
    void mandatedCompletionStatusSurvivesARoundTrip() throws Exception {
        AbstractContract reloaded = reparse(write(fullyPopulatedContract()));

        assertEquals(MissionStatus.PARTIAL, reloaded.getMandatedCompletionStatus());
    }

    @Test
    void anUnsetMandatedCompletionStatusStaysUnsetAcrossARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMandatedCompletionStatus(null);

        AbstractContract reloaded = reparse(write(contract));

        assertNull(reloaded.getMandatedCompletionStatus(), "an unset outcome must stay unset");
    }

    @Test
    void anUnsetFinalPayoutStaysUnsetAcrossARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING));

        AbstractContract reloaded = reparse(write(contract));

        assertNull(reloaded.getFinalPayout(), "an unset payout must not come back as a payout that overrides escrow");
    }

    @Test
    void aDeliberateZeroPayoutSurvivesARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING, false, Money.zero()));

        AbstractContract reloaded = reparse(write(contract));

        assertEquals(Money.zero(), reloaded.getFinalPayout(), "a zero payout must still block the remaining escrow");
    }

    /**
     * Saves written before the final payout became nullable stored a zero payout on every contract, under the
     * {@code routedPayout} tag, to mean "not set". Reading that back as a real zero would wipe the remaining escrow of
     * any contract completed before its end date.
     */
    @Test
    void aZeroRoutedPayoutFromAnOlderSaveIsReadAsUnset() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING, false, Money.zero()));
        String legacyXml = write(contract).replace("finalPayout>", "routedPayout>");

        AbstractContract reloaded = reparse(legacyXml);

        assertNull(reloaded.getFinalPayout());
    }

    @Test
    void aNonZeroRoutedPayoutFromAnOlderSaveIsKept() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        String legacyXml = write(contract).replace("finalPayout>", "routedPayout>");

        AbstractContract reloaded = reparse(legacyXml);

        assertEquals(Money.of(90_000), reloaded.getFinalPayout());
    }

    @Test
    void theLegacyRoutedMoraleLevelIsReadAsScattered() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.SCATTERED));
        String legacyXml = write(contract).replace("<moraleLevel>SCATTERED</moraleLevel>",
              "<moraleLevel>ROUTED</moraleLevel>");

        AbstractContract reloaded = reparse(legacyXml);

        assertEquals(ContractMoraleLevel.SCATTERED, reloaded.getMoraleLevel());
    }

    /**
     * Writes a contract with the given player objective as a save from before the raid model would: routed, with a
     * rout end date.
     */
    private String legacyRoutedXml(ContractObjectiveType objectiveType) throws Exception {
        return legacyRoutedXml(objectiveType, "3051-02-01");
    }

    /**
     * As {@link #legacyRoutedXml(ContractObjectiveType)}, with the given rout end date. The contract starts on
     * {@link #START}.
     */
    private String legacyRoutedXml(ContractObjectiveType objectiveType, String routEndDate) throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setObjectiveData(new ContractObjectiveData(objectiveType, ContractObjectiveType.PLANETARY_ASSAULT));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.SCATTERED, true, null));
        return write(contract).replace("<moraleLevel>SCATTERED</moraleLevel>", "<moraleLevel>ROUTED</moraleLevel>")
                     .replace("<peaceful>true</peaceful>", "<routEndDate>" + routEndDate + "</routEndDate>");
    }

    @Test
    void aLegacyGarrisonStillInTheRoutItBeganWithHasNotBeenRaided() throws Exception {
        // The contract's first rout began on its start date and ended a whole number of months later, less a day
        AbstractContract reloaded = reparse(legacyRoutedXml(ContractObjectiveType.GARRISON_DUTY,
              START.plusMonths(2).minusDays(1).toString()));

        assertFalse(reloaded.hasBeenRaided(), "its first raid, and any Batchall, are still to come");
    }

    @Test
    void aLegacyGarrisonInALaterRoutEndingWithinThreeMonthsHasBeenRaided() throws Exception {
        // A rout begun mid-month, after the enemy's first raid, can still end within three months of the start
        AbstractContract reloaded = reparse(legacyRoutedXml(ContractObjectiveType.GARRISON_DUTY,
              START.plusMonths(1).plusDays(14).plusMonths(1).minusDays(1).toString()));

        assertTrue(reloaded.hasBeenRaided(), "the enemy came back from its first rout, bringing any Batchall then");
    }

    @Test
    void aLegacyGarrisonInALaterRoutHasBeenRaided() throws Exception {
        AbstractContract reloaded = reparse(legacyRoutedXml(ContractObjectiveType.RETAINER,
              START.plusMonths(5).toString()));

        assertTrue(reloaded.hasBeenRaided(), "the enemy came back from an earlier rout, bringing any Batchall then");
    }

    @Test
    void aGarrisonWithAnActiveEnemyInASaveFromBeforeTheRaidModelHasBeenRaided() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setObjectiveData(new ContractObjectiveData(ContractObjectiveType.GARRISON_DUTY,
              ContractObjectiveType.PLANETARY_ASSAULT));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING));

        AbstractContract reloaded = parse(write(contract), new Version("0.51.00"));

        assertTrue(reloaded.hasBeenRaided(), "under the old model the enemy only fights once its first rout has ended");
    }

    @Test
    void anyOtherContractInASaveFromBeforeTheRaidModelHasNotBeenRaided() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setObjectiveData(new ContractObjectiveData(ContractObjectiveType.PLANETARY_ASSAULT,
              ContractObjectiveType.CADRE_DUTY));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING));

        AbstractContract reloaded = parse(write(contract), new Version("0.51.00"));

        assertFalse(reloaded.hasBeenRaided(), "only garrison-type contracts are raided");
    }

    @Test
    void aGarrisonWithAnActiveEnemyInAnEarlierReleaseOfTheSameVersionHasBeenRaided() throws Exception {
        // Releases of 0.51.01 shipped before the raid model did, so the version alone cannot tell the models apart
        AbstractContract contract = fullyPopulatedContract();
        contract.setObjectiveData(new ContractObjectiveData(ContractObjectiveType.GARRISON_DUTY,
              ContractObjectiveType.PLANETARY_ASSAULT));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING));

        AbstractContract reloaded = parse(write(contract), new Version("0.51.01.8"));

        assertTrue(reloaded.hasBeenRaided(), "an active enemy has always raided, so its Batchall has come");
    }

    @Test
    void aPeacefulGarrisonInACurrentSaveKeepsItsOwnRecord() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setObjectiveData(new ContractObjectiveData(ContractObjectiveType.GARRISON_DUTY,
              ContractObjectiveType.PLANETARY_ASSAULT));
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING, true, null));

        assertFalse(reparse(write(contract)).hasBeenRaided(), "the first raid, and its Batchall, are still to come");

        contract.setHasBeenRaided(true);
        assertTrue(reparse(write(contract)).hasBeenRaided(), "a garrison between raids remembers the raids before");
    }

    /**
     * Saves from before the raid model gave a rout an end date. On a Garrison Duty contract that rout was a lull with
     * no enemy activity, so it now reads as a peaceful spell between raids, and the enemy returns from it at Stalemate.
     */
    @Test
    void aLegacyGarrisonRoutEndDateIsReadAsPeacefulAtStalemate() throws Exception {
        AbstractContract reloaded = reparse(legacyRoutedXml(ContractObjectiveType.GARRISON_DUTY));

        assertTrue(reloaded.getMoraleData().peaceful());
        assertEquals(ContractMoraleLevel.STALEMATE, reloaded.getMoraleLevel());
    }

    @Test
    void aLegacyRoutEndDateOnAnyOtherContractEndsTheLull() throws Exception {
        AbstractContract reloaded = reparse(legacyRoutedXml(ContractObjectiveType.OBJECTIVE_RAID));

        assertFalse(reloaded.getMoraleData().peaceful(), "only a raided garrison keeps a peaceful flag");
        assertEquals(ContractMoraleLevel.STALEMATE, reloaded.getMoraleLevel());
    }

    @Test
    void anEmergencyExtensionStartSurvivesARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setEmergencyExtensionStartDate(START.plusMonths(6).plusDays(1));

        AbstractContract reloaded = reparse(write(contract));

        assertEquals(START.plusMonths(6).plusDays(1), reloaded.getEmergencyExtensionStartDate());
    }

    @Test
    void aRaidedContractStaysRaidedAcrossARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setHasBeenRaided(true);

        assertTrue(reparse(write(contract)).hasBeenRaided());
    }

    @Test
    void aContractNeverRaidedWritesNoRaidedTag() throws Exception {
        AbstractContract contract = fullyPopulatedContract();

        String xml = write(contract);

        assertFalse(xml.contains("<hasBeenRaided>"));
        assertFalse(reparse(xml).hasBeenRaided());
    }

    @Test
    void aContractNeverExtendedHasNoEmergencyExtensionStart() throws Exception {
        AbstractContract contract = fullyPopulatedContract();

        String xml = write(contract);

        assertFalse(xml.contains("<emergencyExtensionStartDate>"));
        assertNull(reparse(xml).getEmergencyExtensionStartDate());
    }

    @Test
    void aContractThatIsNotPeacefulWritesNoPeacefulTag() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setMoraleData(new MoraleData(ContractMoraleLevel.ADVANCING));

        assertFalse(write(contract).contains("<peaceful>"));
    }

    // endregion round trip

    // region concrete types

    @ParameterizedTest
    @ValueSource(classes = { ChaosContract.class, ChaosGameWorlds.class, ChaosActOfPiracy.class, ShellContract.class })
    void concreteContractTypeIsPreservedAcrossARoundTrip(Class<? extends AbstractContract> contractClass)
          throws Exception {
        AbstractContract contract = contractClass.getDeclaredConstructor().newInstance();
        contract.setScheduleData(new ContractScheduleData(START, START.plusMonths(3), 3));
        contract.setContractName("Typed");

        AbstractContract reloaded = reparse(write(contract));

        assertInstanceOf(contractClass, reloaded, "the concrete contract type must be restored from the save");
    }

    @Test
    void openEndedShellContractSurvivesARoundTrip() throws Exception {
        ShellContractDetails details = new ShellContractDetails("Shell", "A holder for manual scenarios",
              ContractObjectiveType.RECON_RAID, "FS", "FS Name", "DC", "DC Name", "Terra", "Terra", START, 4, true,
              Money.of(25_000), ChaosContractStepsTable.STEP_FIVE, ContractCommandRights.LIAISON);
        ShellContract contract = ShellContractFactory.create(details, null, null);

        AbstractContract reloaded = reparse(write(contract));

        assertInstanceOf(ShellContract.class, reloaded);
        assertEquals(MissionStatus.ACTIVE, reloaded.getStatus());
        assertEquals(START, reloaded.getStartDate());
        assertNull(reloaded.getEndingDate(), "an open-ended contract must still have no end date after loading");
        assertEquals(0, reloaded.getLengthInMonths());
        assertTrue(reloaded.isActiveOn(START.plusYears(10)), "an open-ended contract runs until it is completed");
        assertEquals("FS", reloaded.getEmployerFactionCode());
        assertEquals("DC Name", reloaded.getEnemyDisplayName());
        assertEquals("Terra", reloaded.getTargetSystemId());
        assertEquals(Money.of(25_000), reloaded.getMonthlyPayOut());
        assertEquals(ChaosContractStepsTable.STEP_FIVE, reloaded.getSalvageRightsStep());
        assertEquals(ContractCommandRights.LIAISON, reloaded.getCommandRights());
    }

    // endregion concrete types

    // region negotiator resolution

    /**
     * Contracts are written inside {@code <info>}, which the loader parses before the personnel roster exists, so the
     * player's negotiator cannot be looked up while the contract is being read. The codec stashes the raw id for the
     * loader to resolve in a later pass.
     */
    @Test
    void playerNegotiatorIsStashedAsAPendingIdRatherThanResolvedDuringTheRead() throws Exception {
        UUID negotiatorId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<playerNegotiatorId>" + negotiatorId + "</playerNegotiatorId>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals(negotiatorId, reloaded.getPendingPlayerNegotiatorId());
        assertNull(reloaded.getPlayerNegotiator(), "the roster does not exist yet, so nothing can be resolved");
    }

    // endregion negotiator resolution

    // region robustness

    @Test
    void contractWithoutATypeAttributeFailsSoftRatherThanThrowing() throws Exception {
        assertNull(parse("<contract><contractName>Nameless</contractName></contract>"),
              "a contract element with no type attribute cannot be instantiated and must return null");
    }

    @Test
    void unknownContractTypeFailsSoftRatherThanThrowing() throws Exception {
        assertNull(parse("<contract type=\"mekhq.campaign.mission.NoSuchContract\"/>"),
              "an unknown class must be logged and skipped, never thrown into the loader");
    }

    @Test
    void unknownElementIsIgnoredAndTheRemainingFieldsStillLoad() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<somethingFromTheFuture>42</somethingFromTheFuture>"
                           + "<contractName>Still Here</contractName>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals("Still Here", reloaded.getName(), "an unrecognized tag must not abort the rest of the contract");
    }

    @Test
    void malformedFieldIsSkippedAndTheRemainingFieldsStillLoad() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<scale>not-a-number</scale>"
                           + "<contractName>Still Here</contractName>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals("Still Here", reloaded.getName(), "one unparseable field must not lose the whole contract");
        assertEquals(0, reloaded.getScale(), "the unparseable field keeps its default");
    }

    @Test
    void malformedNestedRecordFieldIsSkippedAndTheRecordStillLoads() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<scheduleData>"
                           + "<startDate>not-a-date</startDate>"
                           + "<lengthInMonths>6</lengthInMonths>"
                           + "</scheduleData>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals(6, reloaded.getLengthInMonths(), "a bad field inside a record must not lose its siblings");
        assertNull(reloaded.getStartDate());
    }

    // endregion robustness

    // region salvage taper

    @Test
    void anExactScaleSurvivesARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setScale(3.456789);

        AbstractContract reloaded = reparse(write(contract));

        assertEquals(3.456789, reloaded.getExactScale(), 1e-12);
        assertEquals(3, reloaded.getScale(), "the whole Scale still rounds to the nearest whole number");
    }

    @Test
    void aWholeNumberScaleFromAnOlderSaveIsRead() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<scale>3</scale>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals(3.0, reloaded.getExactScale(), 1e-12);
        assertEquals(3, reloaded.getScale());
    }

    @Test
    void aTaperedSalvageMultiplierSurvivesARoundTrip() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setSalvageTaperMultiplier(5.0 / 7.0);

        AbstractContract reloaded = reparse(write(contract));

        assertEquals(5.0 / 7.0, reloaded.getSalvageTaperMultiplier(), 1e-12);
    }

    @Test
    void aTaperedContractIsIdempotentAcrossTwoRoundTrips() throws Exception {
        AbstractContract contract = fullyPopulatedContract();
        contract.setSalvageTaperMultiplier(0.65);
        String firstPass = write(contract);

        String secondPass = write(reparse(firstPass));

        assertEquals(firstPass, secondPass);
    }

    /** Untapered contracts write nothing, so saves made without the option are unchanged. */
    @Test
    void anUntaperedContractDoesNotWriteTheTag() {
        AbstractContract contract = fullyPopulatedContract();
        contract.setSalvageTaperMultiplier(1.0);

        assertFalse(write(contract).contains("salvageTaperMultiplier"));
    }

    /** Saves from before the taper existed have no tag and must load with full salvage. */
    @Test
    void aSaveWithoutTheTagLoadsWithFullSalvage() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<contractName>Old Save</contractName>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals(1.0, reloaded.getSalvageTaperMultiplier());
    }

    @Test
    void aMalformedTaperIsSkippedAndLeavesFullSalvage() throws Exception {
        String xml = "<contract type=\"" + ChaosContract.class.getName() + "\">"
                           + "<salvageTaperMultiplier>not-a-number</salvageTaperMultiplier>"
                           + "<contractName>Still Here</contractName>"
                           + "</contract>";

        AbstractContract reloaded = parse(xml);

        assertNotNull(reloaded);
        assertEquals("Still Here", reloaded.getName());
        assertEquals(1.0, reloaded.getSalvageTaperMultiplier());
    }

    // endregion salvage taper

    // region helpers

    private String write(AbstractContract contract) {
        StringWriter stringWriter = new StringWriter();
        try (PrintWriter printWriter = new PrintWriter(stringWriter)) {
            ContractXmlCodec.writeContract(printWriter, 0, contract, campaign);
        }
        return stringWriter.toString();
    }

    private AbstractContract reparse(String contractXml) throws Exception {
        AbstractContract contract = parse(contractXml);
        assertNotNull(contract, "re-parse of a written contract returned null");
        return contract;
    }

    private AbstractContract parse(String contractXml) throws Exception {
        return parse(contractXml, VERSION);
    }

    private AbstractContract parse(String contractXml, Version version) throws Exception {
        try (InputStream inputStream = new ByteArrayInputStream(contractXml.getBytes(StandardCharsets.UTF_8))) {
            Document document = MHQXMLUtility.newSafeDocumentBuilder().parse(inputStream);
            assertEquals(CONTRACT_TAG, document.getDocumentElement().getNodeName());
            return ContractXmlCodec.readContract(document.getDocumentElement(), campaign, version);
        }
    }

    private static void assertCoreFieldsEqual(AbstractContract expected, AbstractContract actual) {
        assertEquals(expected.getId(), actual.getId(), "contractId");
        assertEquals(expected.getName(), actual.getName(), "contractName");
        assertEquals(expected.isNameOperationCodename(), actual.isNameOperationCodename(), "nameIsOperationCodename");
        assertEquals(expected.getDescription(), actual.getDescription(), "description");
        assertEquals(expected.getScale(), actual.getScale(), "scale");
        assertEquals(expected.getTrackCount(), actual.getTrackCount(), "trackCount");
        assertEquals(expected.getScenarioSchedule(), actual.getScenarioSchedule(), "scenarioSchedule");
        assertEquals(expected.getNature(), actual.getNature(), "nature");
        assertTrue(actual.isProvingGround(), "provingGround");
        assertEquals(expected.getSharesPercent(), actual.getSharesPercent(), "sharesPercent");
        assertEquals(expected.getStatus(), actual.getStatus(), "missionStatus");
        assertEquals(expected.getSalvagedByUnitValue(), actual.getSalvagedByUnitValue(), "salvagedByUnitValue");
        assertEquals(expected.getSalvagedByEmployerValue(), actual.getSalvagedByEmployerValue(),
              "salvagedByEmployerValue");

        assertEquals(expected.getEmployerType(), actual.getEmployerType(), "employer type");
        assertEquals(expected.getEmployerFactionCode(), actual.getEmployerFactionCode(), "employer factionCode");
        assertEquals(expected.getEmployerDisplayName(), actual.getEmployerDisplayName(), "employer displayName");
        assertEquals(expected.getEmployerForceSkill(), actual.getEmployerForceSkill(), "employer forceSkill");
        assertEquals(expected.getEmployerEquipmentRating(), actual.getEmployerEquipmentRating(),
              "employer equipmentRating");
        assertEquals(expected.getEmployerColor(), actual.getEmployerColor(), "employer color");

        assertEquals(expected.getEnemyFactionCode(), actual.getEnemyFactionCode(), "enemy factionCode");
        assertEquals(expected.getEnemySponsorFactionCode(), actual.getEnemySponsorFactionCode(),
              "enemy sponsorFactionCode");
        assertEquals(expected.getEnemyDisplayName(), actual.getEnemyDisplayName(), "enemy displayName");
        assertEquals(expected.getEnemyForceSkill(), actual.getEnemyForceSkill(), "enemy forceSkill");
        assertEquals(expected.getEnemyEquipmentRating(), actual.getEnemyEquipmentRating(), "enemy equipmentRating");
        assertEquals(expected.getEnemyColour(), actual.getEnemyColour(), "enemy color");
        assertFalse(actual.isBatchallAccepted(), "batchallAccepted");

        assertEquals(expected.getContractTerms(), actual.getContractTerms(), "contractTerms");
        assertEquals(expected.getObjectiveData(), actual.getObjectiveData(), "objectiveData");
        assertEquals(expected.getContractFinanceData(), actual.getContractFinanceData(), "contractFinanceData");
        assertEquals(expected.getScheduleData(), actual.getScheduleData(), "scheduleData");
        assertEquals(expected.getSystemsTargetData(), actual.getSystemsTargetData(), "systemsTargetData");
        assertEquals(expected.getRentedFacilitiesData(), actual.getRentedFacilitiesData(), "rentedFacilitiesData");
        assertEquals(expected.getMoraleData(), actual.getMoraleData(), "moraleData");
        assertEquals(expected.getNegotiationData(), actual.getNegotiationData(), "negotiationData");
    }

    // endregion helpers
}
