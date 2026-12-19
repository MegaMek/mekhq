/*
 * Copyright (C) 2019-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq;

import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.Month;

import megamek.SuiteConstants;

/**
 * These are constants that hold across MekHQ.
 */
public final class MHQConstants extends SuiteConstants {
    // region General Constants
    public static final String PROJECT_NAME = "MekHQ";
    public static final int AS_TECH_TEAM_SIZE = 6;
    public static final int MEDIC_TEAM_SIZE = 4;
    public static final int MAX_JUMP_RADIUS = 30; //
    public static final int PREGNANCY_STANDARD_DURATION = 280; // standard duration of a pregnancy in days (40 weeks)
    public static final String EGO_OBJECTIVE_NAME = "Player";
    public static final String DISCORD_LINK = "https://discord.gg/megamek";
    /**
     * The #bug-reports channel, where players without a GitHub account report a bug by typing {@code /bug}. It
     * opens only for members of the server; others join through {@link #DISCORD_LINK} first.
     */
    public static final String DISCORD_BUG_REPORT_LINK = "https://discord.com/channels/458705327911731231/1579666389302644836";
    // endregion General Constants

    // region Faction Generation Constants
    public static final int FACTION_GENERATOR_BORDER_RANGE_IS = 60;
    public static final int FACTION_GENERATOR_BORDER_RANGE_CLAN = 90;
    public static final int FACTION_GENERATOR_BORDER_RANGE_NEAR_PERIPHERY = 90;
    public static final int FACTION_GENERATOR_BORDER_RANGE_DEEP_PERIPHERY = 210; // a bit more than this distance
    // between HL and NC
    // endregion Faction Generation Constants

    // region GUI Constants
    public static final String COMMAND_OPEN_POPUP = "SHIFT_F10";
    public static final int BASE_SCROLLER_THRESHOLD = 20;
    // endregion GUI Constants

    // region MHQOptions
    // region Display
    public static final String DISPLAY_NODE = "mekhq/prefs/display";
    public static final String DISPLAY_DATE_FORMAT = "displayDateFormat";
    public static final String LONG_DISPLAY_DATE_FORMAT = "longDisplayDateFormat";
    public static final String WORK_TIME_DISPLAY = "workTimeDisplay";
    public static final String HIDE_UNIT_FLUFF = "hideUnitFluff";
    public static final String HISTORICAL_DAILY_LOG = "historicalDailyLog";
    public static final int MAX_HISTORICAL_LOG_DAYS = 120; // max number of days that will be stored in the history,
    // also used as a limit in the UI
    // Keeps the key the setting was saved under when the dialog was the Company Generator, so an existing
    // preferences file still applies; only the constant was renamed.
    public static final String SHOW_COMMAND_GENERATOR = "showCompanyGenerator";
    public static final String SHOW_UNIT_PICTURES_ON_TOE = "showUnitPicturesOnTOE";
    public static final String SHOW_WARRIORS_ALMANAC = "showWarriorsAlmanac";
    public static final String LOCK_MAIN_TAB_ORDER = "lockMainTabOrder";
    public static final String LOCK_MAIN_TAB_DETACHING = "lockMainTabDetaching";

    // Personnel record logs - controls whether each personnel record section starts expanded
    public static final String DISPLAY_PERSONNEL_LOG = "displayPersonnelLog";
    public static final String DISPLAY_SCENARIO_LOG = "displayScenarioLog";
    public static final String DISPLAY_KILL_RECORD = "displayKillRecord";
    public static final String DISPLAY_MEDICAL_RECORD = "displayMedicalRecord";
    public static final String DISPLAY_PATIENT_RECORD = "displayPatientRecord";
    public static final String DISPLAY_ASSIGNMENT_RECORD = "displayAssignmentRecord";
    public static final String DISPLAY_PERFORMANCE_RECORD = "displayPerformanceRecord";

    // Unit record logs - controls whether each unit log section starts expanded
    public static final String DISPLAY_UNIT_LOG = "displayUnitLog";
    public static final String DISPLAY_UNIT_KILL_LOG = "displayUnitKillLog";
    public static final String DISPLAY_UNIT_CREW_LOG = "displayUnitCrewLog";
    public static final String DISPLAY_UNIT_DEPLOYMENT_LOG = "displayUnitDeploymentLog";
    public static final String DISPLAY_UNIT_REPAIR_LOG = "displayUnitRepairLog";

    // region Command Center Tab
    @Deprecated(since = "0.50.07", forRemoval = true)
    public static final String COMMAND_CENTER_USE_UNIT_MARKET = "commandCenterUseUnitMarket";
    @Deprecated(since = "0.51.0", forRemoval = true)
    public static final String COMMAND_CENTER_MRMS = "commandCenterMRMS";
    // endregion Command Center Tab

    // region Interstellar Map Tab
    public static final String INTERSTELLAR_MAP_SHOW_JUMP_RADIUS = "interstellarMapShowJumpRadius";
    public static final String INTERSTELLAR_MAP_SHOW_JUMP_RADIUS_MINIMUM_ZOOM = "interstellarMapShowJumpRadiusMinimumZoom";
    public static final String INTERSTELLAR_MAP_JUMP_RADIUS_COLOUR = "interstellarMapJumpRadiusColour";
    public static final String INTERSTELLAR_MAP_SHOW_PLANETARY_ACQUISITION_RADIUS = "interstellarMapShowPlanetaryAcquisitionRadius";
    public static final String INTERSTELLAR_MAP_SHOW_PLANETARY_ACQUISITION_RADIUS_MINIMUM_ZOOM = "interstellarMapShowPlanetaryAcquisitionRadiusMinimumZoom";
    public static final String INTERSTELLAR_MAP_PLANETARY_ACQUISITION_RADIUS_COLOUR = "interstellarMapPlanetaryAcquisitionRadiusColour";
    public static final String INTERSTELLAR_MAP_SHOW_CONTRACT_SEARCH_RADIUS = "interstellarMapShowContractSearchRadius";
    public static final String INTERSTELLAR_MAP_CONTRACT_SEARCH_RADIUS_COLOUR = "interstellarMapContractSearchRadiusColour";
    // endregion Interstellar Map Tab

    // region Personnel Tab
    public static final String PERSONNEL_FILTER_STYLE = "personnelFilterStyle";
    public static final String PERSONNEL_FILTER_ON_PRIMARY_ROLE = "personnelFilterOnPrimaryRole";
    public static final String USE_UNIFIED_DAILY_REPORT = "useUnifiedDailyReport";
    public static final String USE_AGGREGATE_DAILY_REPORT = "useAggregateDailyReport";
    // endregion Personnel Tab
    // endregion Display

    // region Colours
    public static final String DEPLOYED_FOREGROUND = "deployedForeground";
    public static final String DEPLOYED_BACKGROUND = "deployedBackground";
    public static final String BELOW_CONTRACT_MINIMUM_FOREGROUND = "belowContractMinimumForeground";
    public static final String BELOW_CONTRACT_MINIMUM_BACKGROUND = "belowContractMinimumBackground";
    public static final String IN_TRANSIT_FOREGROUND = "inTransitForeground";
    public static final String IN_TRANSIT_BACKGROUND = "inTransitBackground";
    public static final String QUEUED_FOR_TRAVEL_FOREGROUND = "queuedForTravelForeground";
    public static final String QUEUED_FOR_TRAVEL_BACKGROUND = "queuedForTravelBackground";
    public static final String PENDING_REFIT_FOREGROUND = "pendingRefitForeground";
    public static final String PENDING_REFIT_BACKGROUND = "pendingRefitBackground";
    public static final String REFITTING_FOREGROUND = "refittingForeground";
    public static final String REFITTING_BACKGROUND = "refittingBackground";
    public static final String MOTHBALLING_FOREGROUND = "mothballingForeground";
    public static final String MOTHBALLING_BACKGROUND = "mothballingBackground";
    public static final String MOTHBALLED_FOREGROUND = "mothballedForeground";
    public static final String MOTHBALLED_BACKGROUND = "mothballedBackground";
    public static final String NOT_REPAIRABLE_FOREGROUND = "notRepairableForeground";
    public static final String NOT_REPAIRABLE_BACKGROUND = "notRepairableBackground";
    public static final String NON_FUNCTIONAL_FOREGROUND = "nonFunctionalForeground";
    public static final String NON_FUNCTIONAL_BACKGROUND = "nonFunctionalBackground";
    public static final String NEEDS_PARTS_FIXED_FOREGROUND = "needsPartsFixedForeground";
    public static final String NEEDS_PARTS_FIXED_BACKGROUND = "needsPartsFixedBackground";
    public static final String UNMAINTAINED_FOREGROUND = "unmaintainedForeground";
    public static final String UNMAINTAINED_BACKGROUND = "unmaintainedBackground";
    public static final String UNCREWED_FOREGROUND = "uncrewedForeground";
    public static final String UNCREWED_BACKGROUND = "uncrewedBackground";
    public static final String LOAN_OVERDUE_FOREGROUND = "loanOverdueForeground";
    public static final String LOAN_OVERDUE_BACKGROUND = "loanOverdueBackground";
    public static final String INJURED_FOREGROUND = "injuredForeground";
    public static final String INJURED_BACKGROUND = "injuredBackground";
    public static final String HEALED_INJURIES_FOREGROUND = "healedInjuriesForeground";
    public static final String HEALED_INJURIES_BACKGROUND = "healedInjuriesBackground";
    public static final String PREGNANT_FOREGROUND = "pregnantForeground";
    public static final String PREGNANT_BACKGROUND = "pregnantBackground";
    public static final String GONE_FOREGROUND = "goneForeground";
    public static final String GONE_BACKGROUND = "goneBackground";
    public static final String ABSENT_FOREGROUND = "absentForeground";
    public static final String ABSENT_BACKGROUND = "absentBackground";
    public static final String FATIGUED_FOREGROUND = "fatiguedForeground";
    public static final String FATIGUED_BACKGROUND = "fatiguedBackground";
    public static final String WORKING_FOREGROUND = "workingForeground";
    public static final String WORKING_BACKGROUND = "workingBackground";
    public static final String AWAY_FROM_MAIN_FORCE_FOREGROUND = "awayFromMainForceForeground";
    public static final String AWAY_FROM_MAIN_FORCE_BACKGROUND = "awayFromMainForceBackground";
    public static final String STRAT_CON_HEX_COORD_FOREGROUND = "stratconHexCoordForeground";
    public static final String USE_ALTERNATE_STRAT_CON_FOG_OF_WAR = "useAlternateStratConFogOfWar";
    public static final String SHOW_STRAT_CON_SECTOR_ENVIRONMENT = "showStratConSectorEnvironment";
    public static final String SHOW_STRAT_CON_FACILITY_EFFECTS = "showStratConFacilityEffects";
    public static final String FONT_COLOR_NEGATIVE = "fontColorNegative";
    public static final String FONT_COLOR_AMAZING = "fontColorAmazing";
    public static final String FONT_COLOR_POSITIVE = "fontColorPositive";
    public static final String FONT_COLOR_WARNING = "fontColorWarning";
    public static final String FONT_COLOR_SKILL_ULTRAGREEN = "fontColorSkillUltraGreen";
    public static final String FONT_COLOR_SKILL_GREEN = "fontColorSkillGreen";
    public static final String FONT_COLOR_SKILL_REGULAR = "fontColorSkillRegular";
    public static final String FONT_COLOR_SKILL_VETERAN = "fontColorSkillVeteran";
    public static final String FONT_COLOR_SKILL_ELITE = "fontColorSkillElite";
    // endregion Colours

    // region Fonts
    public static final String FONTS_NODE = "mekhq/prefs/fonts";
    public static final String MEDICAL_VIEW_DIALOG_HANDWRITING_FONT = "medicalViewDialogHandwritingFont";
    // endregion Fonts

    // region Autosave
    public static final String AUTOSAVE_NODE = "mekhq/prefs/autosave";
    public static final String NO_SAVE_KEY = "noSave";
    public static final String SAVE_DAILY_KEY = "saveDaily";
    public static final String SAVE_WEEKLY_KEY = "saveWeekly";
    public static final String SAVE_MONTHLY_KEY = "saveMonthly";
    public static final String SAVE_YEARLY_KEY = "saveYearly";
    public static final String SAVE_BEFORE_SCENARIOS_KEY = "saveBeforeScenarios";
    public static final String SAVE_AFTER_SCENARIOS_KEY = "saveAfterScenarios";
    public static final String SAVE_BEFORE_MISSION_END = "saveBeforeMissionEnd";
    public static final String MAXIMUM_NUMBER_SAVES_KEY = "maximumNumberAutoSaves";
    public static final int DEFAULT_NUMBER_SAVES = 5;
    // endregion Autosave

    // region New Day
    public static final String NEW_DAY_NODE = "mekhq/prefs/newDay";
    public static final String NEW_DAY_AS_TECH_POOL_FILL = "newDayAstechPoolFill";
    public static final String NEW_DAY_MEDIC_POOL_FILL = "newDayMedicPoolFill";
    public static final String NEW_DAY_SOLDIER_POOL_FILL = "newDaySoldierPoolFill";
    public static final String NEW_DAY_BATTLE_ARMOR_POOL_FILL = "newDayBattleArmorPoolFill";
    public static final String NEW_DAY_VEHICLE_CREW_GROUND_POOL_FILL = "newDayVehicleCrewGroundPoolFill";
    public static final String NEW_DAY_VEHICLE_CREW_VTOL_POOL_FILL = "newDayVehicleCrewVTOLPoolFill";
    public static final String NEW_DAY_VEHICLE_CREW_NAVAL_POOL_FILL = "newDayVehicleCrewNavalPoolFill";
    public static final String NEW_DAY_VESSEL_PILOT_POOL_FILL = "newDayVesselPilotPoolFill";
    public static final String NEW_DAY_VESSEL_GUNNER_POOL_FILL = "newDayVesselGunnerPoolFill";
    public static final String NEW_DAY_VESSEL_CREW_POOL_FILL = "newDayVesselCrewPoolFill";
    public static final String NEW_DAY_AS_TECH_POOL_NO_RELEASE = "newDayAstechPoolNoRelease";
    public static final String NEW_DAY_MEDIC_POOL_NO_RELEASE = "newDayMedicPoolNoRelease";
    public static final String NEW_DAY_SOLDIER_POOL_NO_RELEASE = "newDaySoldierPoolNoRelease";
    public static final String NEW_DAY_BATTLE_ARMOR_POOL_NO_RELEASE = "newDayBattleArmorPoolNoRelease";
    public static final String NEW_DAY_VEHICLE_CREW_GROUND_POOL_NO_RELEASE = "newDayVehicleCrewGroundPoolNoRelease";
    public static final String NEW_DAY_VEHICLE_CREW_VTOL_POOL_NO_RELEASE = "newDayVehicleCrewVTOLPoolNoRelease";
    public static final String NEW_DAY_VEHICLE_CREW_NAVAL_POOL_NO_RELEASE = "newDayVehicleCrewNavalPoolNoRelease";
    public static final String NEW_DAY_VESSEL_PILOT_POOL_NO_RELEASE = "newDayVesselPilotPoolNoRelease";
    public static final String NEW_DAY_VESSEL_GUNNER_POOL_NO_RELEASE = "newDayVesselGunnerPoolNoRelease";
    public static final String NEW_DAY_VESSEL_CREW_POOL_NO_RELEASE = "newDayVesselCrewPoolNoRelease";
    public static final String NEW_DAY_AUTO_LOGISTICS = "newDayAutoLogistics";
    public static final String NEW_DAY_MRMS = "newDayMRMS";
    public static final String NEW_DAY_OPTIMIZE_MEDICAL_ASSIGNMENTS = "NewDayOptimizeMedicalAssignments";
    public static final String NEW_DAY_AUTOMATE_MAINTENANCE_ASSIGNMENTS = "NewDayAutomateMaintenanceAssignments";
    public static final String NEW_DAY_QUICK_TRAIN = "NewDayQuickTrain";
    public static final String NEW_DAY_QUICK_TRAIN_IGNORE_TRAINING_FORMATIONS =
          "NewDayQuickTrainIgnoreTrainingFormations";
    public static final String NEW_DAY_QUICK_TRAIN_TARGET = "QuickTrainTarget";
    public static final String NEW_DAY_ARTILLERY = "NewDayArtillery";
    public static final String NEW_DAY_SCOUTING = "NewDayScouting";
    public static final String NEW_DAY_ESCAPE = "NewDayEscape";
    public static final String NEW_DAY_LEADERSHIP = "NewDayLeadership";
    public static final String NEW_DAY_TRAINING = "NewDayTraining";
    public static final String NEW_DAY_OTHER_COMMAND = "NewDayOtherCommand";
    public static final String SELF_CORRECT_MAINTENANCE = "SelfCorrectMaintenance";
    public static final String DO_NOT_MOTHBALL_UNITS_IN_BAYS = "doNotMothballUnitsInBays";
    public static final String DO_NOT_MOTHBALL_SALVAGE = "doNotMothballSalvage";
    public static final String NEW_DAY_FORCE_ICON_OPERATIONAL_STATUS = "newDayFormationIconOperationalStatus";
    public static final String NEW_DAY_FORCE_ICON_OPERATIONAL_STATUS_STYLE = "newDayFormationIconOperationalStatusStyle";
    public static final String NEW_DAY_AUTO_FORMATION_ICONS = "newDayAutoFormationIcons";
    // endregion New Day

    // region Campaign XML Save Options
    public static final String XML_SAVES_NODE = "mekhq/prefs/xmlsaves";
    public static final String PREFER_GZIPPED_CAMPAIGN_FILE = "preferGzippedCampaignFile";
    public static final String WRITE_CUSTOMS_TO_XML = "writeCustomsToXML";
    public static final String WRITE_ALL_UNITS_TO_XML = "writeAllUnitsToXML";
    public static final String SAVE_MOTHBALL_STATE = "saveMothballState";
    // endregion Campaign XML Save Options

    // region File Paths
    public static final String FILE_PATH_NODE = "mekhq/prefs/filepaths";
    public static final String RANK_SYSTEMS_DIRECTORY_PATH = "rankSystemsDirectoryPath";
    public static final String INDIVIDUAL_RANK_SYSTEM_DIRECTORY_PATH = "individualRankSystemDirectoryPath";
    public static final String UNIT_SPRITE_EXPORT_DIRECTORY_PATH = "unitSpriteExportDirectoryPath";
    public static final String LAYERED_FORCE_ICON_DIRECTORY_PATH = "layeredFormationIconDirectoryPath";
    // endregion File Paths

    // region Nag Tab
    public static final String NAG_NODE = "mekhq/prefs/nags";
    public static final String NAG_UNMAINTAINED_UNITS = "nagUnmaintainedUnits";
    public static final String NAG_PREGNANT_COMBATANT = "nagPregnantCombatant";
    public static final String NAG_PRISONERS = "nagPrisoners";
    public static final String NAG_HR_STRAIN = "nagHRStrain";
    @Deprecated(since = "0.50.07", forRemoval = true)
    public static final String NAG_ADMIN_STRAIN = "nagAdminStrain";
    public static final String NAG_UNTREATED_PERSONNEL = "nagUntreatedPersonnel";
    @Deprecated(since = "0.50.11", forRemoval = true)
    public static final String NAG_NO_COMMANDER = "nagNoCommander";
    public static final String NAG_CONTRACT_ENDED = "nagContractEnded";
    public static final String NAG_SINGLE_DROP_SET_UP = "nagSingleDropSetUp";
    public static final String NAG_INSUFFICIENT_AS_TECHS = "nagInsufficientAstechs";
    public static final String NAG_INSUFFICIENT_AS_TECH_TIME = "nagInsufficientAstechTime";
    public static final String NAG_INSUFFICIENT_MEDICS = "nagInsufficientMedics";
    public static final String NAG_COMBAT_CHALLENGE = "nagCombatChallenge";
    /** The prefix of the per-contract-type special mechanics briefing keys; the contract type's name follows it. */
    public static final String NAG_CONTRACT_SPECIAL_MECHANICS_PREFIX = "nagContractSpecialMechanics.";
    public static final String NAG_UNRESOLVED_STRAT_CON_CONTACTS = "nagUnresolvedStratConContacts";
    public static final String NAG_STRATCON_FACILITY_BRIEFING = "nagStratConFacilityBriefing";
    public static final String NAG_OUTSTANDING_SCENARIOS = "nagOutstandingScenarios";
    public static final String NAG_EXPIRING_NAV_POINTS = "nagExpiringNavPoints";
    public static final String NAG_INVALID_FACTION = "nagInvalidFaction";
    public static final String NAG_UNABLE_TO_AFFORD_EXPENSES = "nagUnableToAffordExpenses";
    public static final String NAG_UNABLE_TO_AFFORD_RENT = "nagUnableToAffordRent";
    public static final String NAG_UNABLE_TO_AFFORD_LOAN_PAYMENT = "nagUnableToAffordLoanPayment";
    public static final String NAG_UNABLE_TO_AFFORD_JUMP = "nagUnableToAffordJump";
    public static final String NAG_UNABLE_TO_AFFORD_SHOPPING_LIST = "nagUnableToAffordShoppingList";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_COMBAT = "nagSomeoneRandomlyDiedCombat";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_TECH = "nagSomeoneRandomlyDiedTech";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_OTHER_SUPPORT = "nagSomeoneRandomlyDiedOtherSupport";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_CIVILIAN = "nagSomeoneRandomlyDiedCivilian";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_CAMP_FOLLOWER = "nagSomeoneRandomlyDiedCampFollower";
    public static final String NAG_SOMEONE_RANDOMLY_DIED_RETIREE = "nagSomeoneRandomlyDiedRetired";
    public static final String NAG_CONTRACT_JOURNAL_PROMPT = "nagContractJournalPrompt";

    public static final String CONFIRMATION_ACCEPT_CONTRACT = "confirmationAcceptContract";
    public static final String CONFIRMATION_FACTION_STANDINGS_ULTIMATUM = "confirmationFactionStandingsUltimatum";
    public static final String CONFIRMATION_BEGIN_TRANSIT = "confirmationBeginTransit";
    public static final String CONFIRMATION_RESOLVE_SCENARIO = "confirmationResolveScenario";
    public static final String CONFIRMATION_STRATCON_BATCHALL_BREACH = "confirmationStratConBatchallBreach";
    public static final String CONFIRMATION_STRATCON_DEPLOY = "confirmationStratConDeploy";
    public static final String CONFIRMATION_ABANDON_UNITS = "confirmationAbandonUnits";
    public static final String CONFIRMATION_ASSIGN_TECHS = "confirmationAssignTechs";
    public static final String CONFIRMATION_NEW_LIFE_PATH = "confirmationNewLifePath";
    public static final String CONFIRMATION_REGEN_PATH_ID = "confirmationRegenPathId";
    public static final String CONFIRMATION_UPGRADE_LIFE_PATHS = "confirmationUpgradeLifePaths";
    // endregion Nag Tab

    // region Miscellaneous Options
    public static final String MISCELLANEOUS_NODE = "mekhq/prefs/miscellaneous";
    public static final String START_GAME_DELAY = "startGameDelay";
    public static final String START_GAME_CLIENT_DELAY = "startGameClientDelay";
    public static final String START_GAME_CLIENT_RETRY_COUNT = "startGameClientRetryCount";
    public static final String START_GAME_BOT_CLIENT_DELAY = "startGameBotClientDelay";
    public static final String START_GAME_BOT_CLIENT_RETRY_COUNT = "startGameBotClientRetryCount";
    public static final String ENABLE_ABSTRACT_COMBAT_AUTO_RESOLVE = "enableAbstractCombatAutoResolve";
    public static final String DEFAULT_PLAYER_FORCES_OFF_BOARD = "defaultPlayerForcesOffBoard";

    // The augmentation rules last chosen in the Command Generator, remembered so a new campaign
    // starts from the player's own answer rather than from the all-off defaults every time.
    public static final String LAST_USE_IMPLANTS = "lastUseImplants";
    public static final String LAST_NEURAL_INTERFACE_MODE = "lastNeuralInterfaceMode";
    // endregion Miscellaneous Options
    // endregion MHQOptions

    // region File Paths
    // This holds all required file paths not saved as part of MekHQ Options
    public static final String LAYERED_FORCE_ICON_ADJUSTMENT_PATH = "Pieces/Adjustments/";
    public static final String LAYERED_FORCE_ICON_ALPHANUMERIC_PATH = "Pieces/Alphanumerics/";
    public static final String LAYERED_FORCE_ICON_ALPHANUMERIC_BOTTOM_RIGHT_PATH = "Bottom Right/";
    public static final String LAYERED_FORCE_ICON_ALPHANUMERIC_HQ_FILENAME = "HQ.png";
    public static final String LAYERED_FORCE_ICON_BACKGROUND_PATH = "Pieces/Backgrounds/";
    public static final String LAYERED_FORCE_ICON_FORMATION_PATH = "Pieces/Formations/";
    public static final String LAYERED_FORCE_ICON_FORMATION_CLAN_PATH = "Clan/";
    public static final String LAYERED_FORCE_ICON_FORMATION_POINT_FILENAME = "(01) Point.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_STAR_FILENAME = "(02) Star.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_NOVA_FILENAME = "(03) Nova.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_BINARY_FILENAME = "(04) Binary.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_TRINARY_FILENAME = "(06) Trinary.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_CLUSTER_FILENAME = "(08) Cluster.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_GALAXY_FILENAME = "(09) Galaxy.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_COMSTAR_PATH = "ComStar/";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_I_FILENAME = "(01) Level I.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_II_FILENAME = "(02) Level II.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_CHOIR_FILENAME = "(03) Choir.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_III_FILENAME = "(04) Level III.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_IV_FILENAME = "(05) Level IV.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_V_FILENAME = "(06) Level V.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LEVEL_VI_FILENAME = "(07) Level VI.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_INNER_SPHERE_PATH = "Inner Sphere/";
    public static final String LAYERED_FORCE_ICON_FORMATION_TEAM_FILENAME = "(03) Team.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_LANCE_FILENAME = "(04) Lance.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_COMPANY_FILENAME = "(05) Company.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_BATTALION_FILENAME = "(06) Battalion.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_REGIMENT_FILENAME = "(07) Regiment.png";
    public static final String LAYERED_FORCE_ICON_FORMATION_BRIGADE_FILENAME = "(08) Brigade.png";
    public static final String LAYERED_FORCE_ICON_FRAME_PATH = "Pieces/Frames/";
    public static final String LAYERED_FORCE_ICON_DEFAULT_FRAME_FILENAME = "Frame.png";
    public static final String LAYERED_FORCE_ICON_LOGO_PATH = "Pieces/Logos/";
    public static final String LAYERED_FORCE_ICON_FACTION_LOGO_CATEGORY = "Factions";
    public static final String LAYERED_FORCE_ICON_SPECIAL_MODIFIER_PATH = "Pieces/Special Modifiers/";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_BORDER_PATH = "Operational Indicators (Border)/";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_TAB_PATH = "Operational Indicators (Tab)/";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_FULLY_OPERATIONAL_FILENAME = "(01) Green - Fully Operational.png";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_SUBSTANTIALLY_OPERATIONAL_FILENAME = "(02) Yellow - Substantially Operational.png";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_MARGINALLY_OPERATIONAL_FILENAME = "(03) Red - Marginally Operational.png";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_NOT_OPERATIONAL_FILENAME = "(04) Gray - Not Operational.png";
    public static final String LAYERED_FORCE_ICON_OPERATIONAL_STATUS_FACTORY_FRESH_FILENAME = "(05) Blue - Factory Fresh.png";
    public static final String LAYERED_FORCE_ICON_TYPE_PATH = "Pieces/Types/";
    public static final String LAYERED_FORCE_ICON_TYPE_STRAT_OPS_PATH = "StratOps/";
    public static final String LAYERED_FORCE_ICON_BATTLEMEK_LEFT_FILENAME = "BattleMek (Left).png";
    public static final String LAYERED_FORCE_ICON_BATTLEMEK_CENTER_FILENAME = "BattleMek (Center).png";
    public static final String CUSTOM_MEKFILES_DIRECTORY_PATH = "data/mekfiles/customs/";
    public static final String AWARDS_DIRECTORY_PATH = "data/universe/awards/";
    public static final String AWARDS_IMAGE_DIRECTORY_PATH = "data/images/awards";
    public static final String ACADEMY_DIRECTORY_PATH = "data/universe/academies/";
    public static final String RAT_INFO_DIR = "data/universe/ratdata/";
    public static final String LIFE_PATHS_DEFAULT_DIRECTORY_PATH = "data/advancedCharacterBuilder/lifePaths";
    public static final String LIFE_PATHS_USER_DIRECTORY_PATH = "/advancedCharacterBuilder/lifePaths";
    /**
     * Where Life Paths live inside an mm-data checkout, relative to that checkout's root.
     *
     * <p>In a development environment mm-data sits beside this build as a sibling directory, and that checkout is the
     * canonical home of the shipped Life Paths. The copy under {@link #LIFE_PATHS_DEFAULT_DIRECTORY_PATH} is staged
     * from it on launch and overwritten on the next.</p>
     */
    public static final String LIFE_PATHS_MM_DATA_DIRECTORY_PATH = "mm-data/data/advancedCharacterBuilder/lifePaths";
    public static final String ERAS_FILE_PATH = "data/universe/eras.xml";
    public static final String FACTION_HINTS_FILE = "data/universe/factionhints.xml";
    public static final String FACTION_DIPLOMACY_DIRECTORY_PATH = "data/universe/factionDiplomacy";
    public static final String FINANCIAL_INSTITUTIONS_FILE_PATH = "data/universe/financialInstitutions.xml";
    public static final String FINANCIAL_CURRENCIES_FILE_PATH = "data/universe/currencies.xml";
    public static final String RANDOM_DEATH_CAUSES_FILE_PATH = "data/universe/randomDeathCauses.xml";
    public static final String RANKS_FILE_PATH = "data/universe/ranks.xml";
    public static final String CAMPAIGN_PRESET_DIRECTORY = "data/campaignPresets/";
    public static final String USER_FINANCIAL_INSTITUTIONS_FILE_PATH = "userdata/data/universe/financialInstitutions.xml";
    public static final String USER_RANDOM_DEATH_CAUSES_FILE_PATH = "userdata/data/universe/randomDeathCauses.xml";
    public static final String USER_RANKS_FILE_PATH = "userdata/data/universe/ranks.xml";
    public static final String USER_CAMPAIGN_PRESET_DIRECTORY = "userdata/data/campaignPresets/";
    public static final String STRAT_CON_MUL_FILES_DIRECTORY = "data/scenariotemplates/fixedmuls/";
    public static final String PLANETARY_SYSTEM_DIRECTORY_PATH = "data/universe/planetary_systems";
    public static final String FORCE_ICON_PATH = "data/images/force";
    public static final String PERSONNEL_MARKET_DIRECTORY_PATH = "data/universe/markets/personnelMarket/";
    public static final String MAP_GEN_PATH = "data/mapgen";
    public static final String LOGS_PATH = "logs";

    // region StratCon
    public static final String STRAT_CON_REQUIRED_HOSTILE_FACILITY_MODS = "./data/scenariomodifiers/requiredHostileFacilityModifiers.json";
    public static final String STRAT_CON_HOSTILE_FACILITY_MODS = "./data/scenariomodifiers/hostileFacilityModifiers.json";
    public static final String STRAT_CON_ALLIED_FACILITY_MODS = "./data/scenariomodifiers/alliedFacilityModifiers.json";
    public static final String STRAT_CON_GROUND_MODS = "./data/scenariomodifiers/groundBattleModifiers.json";
    public static final String STRAT_CON_AIR_MODS = "./data/scenariomodifiers/airBattleModifiers.json";
    public static final String STRAT_CON_PRIMARY_PLAYER_FORCE_MODS = "./data/scenariomodifiers/primaryPlayerForceModifiers.json";
    public static final String STRAT_CON_SCENARIO_MANIFEST = "./data/scenariotemplates/ScenarioManifest.json";
    public static final String STRAT_CON_USER_SCENARIO_MANIFEST = "./data/scenariotemplates/UserScenarioManifest.json";
    public static final String STRAT_CON_SCENARIO_TEMPLATE_PATH = "./data/scenariotemplates/";
    public static final String STRAT_CON_FACILITY_MANIFEST = "./data/stratconfacilities/facilitymanifest.json";
    public static final String STRAT_CON_USER_FACILITY_MANIFEST = "./data/stratconfacilities/userfacilitymanifest.json";
    public static final String STRAT_CON_FACILITY_PATH = "./data/stratconfacilities/";
    public static final String STRAT_CON_POINT_OF_INTEREST_MANIFEST = "./data/stratconpointsofinterest/pointofinterestmanifest.json";
    public static final String STRAT_CON_USER_POINT_OF_INTEREST_MANIFEST = "./data/stratconpointsofinterest/userpointofinterestmanifest.json";
    public static final String STRAT_CON_POINT_OF_INTEREST_PATH = "./data/stratconpointsofinterest/";
    public static final String FACTION_STANDING_ULTIMATUM_PATH = "./data/universe/factionStandingUltimatums/";
    public static final String STRAT_CON_CONTRACT_MANIFEST = "./data/stratconcontractdefinitions/ContractDefinitionManifest.json";
    public static final String STRAT_CON_USER_CONTRACT_MANIFEST = "./data/stratconcontractdefinitions/UserContractDefinitionManifest.json";
    public static final String STRAT_CON_CONTRACT_PATH = "./data/stratconcontractdefinitions/";

    public static final String STRAT_CON_BIOME_MANIFEST_PATH = "./data/stratconbiomedefinitions/StratConBiomeManifest.json";
    public static final String STRAT_CON_HYDROLOGY_PROFILES_PATH = "./data/stratconbiomedefinitions/HydrologyProfiles.yaml";
    public static final String STRAT_CON_OROGENY_PROFILES_PATH = "./data/stratconbiomedefinitions/OrogenyProfiles.yaml";
    public static final String STRAT_CON_URBAN_PROFILES_PATH = "./data/stratconbiomedefinitions/UrbanProfiles.yaml";
    public static final String STRAT_CON_SECTOR_SHAPE_PROFILES_PATH =
          "./data/stratconbiomedefinitions/SectorShapeProfiles.yaml";
    public static final String TERRAIN_CONDITIONS_ODDS_MANIFEST_PATH = "./data/terrainconditionsodds/TerrainConditionsOddsManifest.yaml";
    public static final String HOSTILE_FACILITY_SCENARIO = "Hostile Facility.json";
    public static final String ALLIED_FACILITY_SCENARIO = "Base Defense.json";
    public static final String SCENARIO_MODIFIER_HOUSE_CO_GROUND = "HouseOfficerGround.json";
    public static final String SCENARIO_MODIFIER_HOUSE_CO_AIR = "HouseOfficerAir.json";
    public static final String SCENARIO_MODIFIER_TRAINEES_AIR = "AlliedTraineesAir.json";
    public static final String SCENARIO_MODIFIER_TRAINEES_GROUND = "AlliedTraineesGround.json";
    // endregion StratCon

    // region StoryArcs
    public static final String STORY_ARC_DIRECTORY = "data/storyarcs/";
    public static final String USER_STORY_ARC_DIRECTORY = "userdata/storyarcs/";
    public static final String STORY_ARC_FILE = "storyArc.xml";
    public static final String STORY_ARC_CAMPAIGN_FILE = "initCampaign.cpnx.gz";
    // endregion StoryArcs

    // region Backgrounds
    public static final String NAME_MIDDLE_WORD_CORPORATE = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/middleWordCorporate.csv").toString();
    public static final String NAME_MIDDLE_WORD_CORPORATE_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/middleWordCorporate.csv").toString();
    public static final String NAME_END_WORD_CORPORATE = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/endWordCorporate.csv").toString();
    public static final String NAME_END_WORD_CORPORATE_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/endWordCorporate.csv").toString();
    public static final String NAME_MIDDLE_WORD_MERCENARY = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/middleWordMercenary.csv").toString();
    public static final String NAME_MIDDLE_WORD_MERCENARY_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/middleWordMercenary.csv").toString();
    public static final String NAME_END_WORD_MERCENARY = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/endWordMercenary.csv").toString();
    public static final String NAME_END_WORD_MERCENARY_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/endWordMercenary.csv").toString();
    public static final String NAME_MIDDLE_WORD_REBEL = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/middleWordRebel.csv").toString();
    public static final String NAME_MIDDLE_WORD_REBEL_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/middleWordRebel.csv").toString();
    public static final String NAME_END_WORD_REBEL = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/endWordRebel.csv").toString();
    public static final String NAME_END_WORD_REBEL_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/endWordRebel.csv").toString();
    public static final String NAME_MIDDLE_WORD_MILITIA = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/middleWordMilitia.csv").toString();
    public static final String NAME_MIDDLE_WORD_MILITIA_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/middleWordMilitia.csv").toString();
    public static final String NAME_END_WORD_MILITIA = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/endWordMilitia.csv").toString();
    public static final String NAME_END_WORD_MILITIA_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/endWordMilitia.csv").toString();
    public static final String NAME_MIDDLE_WORD_CIVILIAN = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/middleWordCivilian.csv").toString();
    public static final String NAME_MIDDLE_WORD_CIVILIAN_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/middleWordCivilian.csv").toString();
    public static final String NAME_END_WORD_CIVILIAN = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/endWordCivilian.csv").toString();
    public static final String NAME_END_WORD_CIVILIAN_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/endWordCivilian.csv").toString();
    public static final String NAME_PRE_FAB = Paths.get(
          "data/universe/backgrounds/randomCompanyNameGenerator/preFab.csv").toString();
    public static final String NAME_PRE_FAB_USER = Paths.get(
          "userdata/data/universe/backgrounds/randomCompanyNameGenerator/preFab.csv").toString();
    // endregion Backgrounds

    // region Oracles
    public static final String ORACLE_DIRECTORY = Paths.get("data/oracles").toString();
    public static final String ORACLE_DIRECTORY_USER = Paths.get("userdata/data/oracles").toString();
    // endregion Oracles

    // region Operation Names
    public static final String OPERATION_NAME_DESCRIPTOR = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/descriptor.csv").toString();
    public static final String OPERATION_NAME_DESCRIPTOR_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/descriptor.csv").toString();
    public static final String OPERATION_NAME_NOUN_ASSASSINATION = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounAssassination.csv").toString();
    public static final String OPERATION_NAME_NOUN_ASSASSINATION_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounAssassination.csv").toString();
    public static final String OPERATION_NAME_NOUN_CADRE_DUTY = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounCadreDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_CADRE_DUTY_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounCadreDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_DIVERSIONARY_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounDiversionaryRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_DIVERSIONARY_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounDiversionaryRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_ESPIONAGE = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounEspionage.csv").toString();
    public static final String OPERATION_NAME_NOUN_ESPIONAGE_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounEspionage.csv").toString();
    public static final String OPERATION_NAME_NOUN_EXTRACTION_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounExtractionRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_EXTRACTION_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounExtractionRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_GARRISON_DUTY = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounGarrisonDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_GARRISON_DUTY_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounGarrisonDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_GUERRILLA_WARFARE = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounGuerrillaWarfare.csv").toString();
    public static final String OPERATION_NAME_NOUN_GUERRILLA_WARFARE_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounGuerrillaWarfare.csv").toString();
    public static final String OPERATION_NAME_NOUN_MOLE_HUNTING = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounMoleHunting.csv").toString();
    public static final String OPERATION_NAME_NOUN_MOLE_HUNTING_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounMoleHunting.csv").toString();
    public static final String OPERATION_NAME_NOUN_OBJECTIVE_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounObjectiveRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_OBJECTIVE_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounObjectiveRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_OBSERVATION_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounObservationRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_OBSERVATION_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounObservationRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_PIRATE_HUNTING = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounPirateHunting.csv").toString();
    public static final String OPERATION_NAME_NOUN_PIRATE_HUNTING_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounPirateHunting.csv").toString();
    public static final String OPERATION_NAME_NOUN_PIRATE_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounPirateRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_PIRATE_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounPirateRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_PLANETARY_ASSAULT = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounPlanetaryAssault.csv").toString();
    public static final String OPERATION_NAME_NOUN_PLANETARY_ASSAULT_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounPlanetaryAssault.csv").toString();
    public static final String OPERATION_NAME_NOUN_RECON_RAID = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounReconRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_RECON_RAID_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounReconRaid.csv").toString();
    public static final String OPERATION_NAME_NOUN_RELIEF_DUTY = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounReliefDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_RELIEF_DUTY_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounReliefDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_RETAINER = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounRetainer.csv").toString();
    public static final String OPERATION_NAME_NOUN_RETAINER_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounRetainer.csv").toString();
    public static final String OPERATION_NAME_NOUN_RIOT_DUTY = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounRiotDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_RIOT_DUTY_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounRiotDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_SABOTAGE = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounSabotage.csv").toString();
    public static final String OPERATION_NAME_NOUN_SABOTAGE_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounSabotage.csv").toString();
    public static final String OPERATION_NAME_NOUN_SECURITY_DUTY = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounSecurityDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_SECURITY_DUTY_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounSecurityDuty.csv").toString();
    public static final String OPERATION_NAME_NOUN_TERRORISM = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounTerrorism.csv").toString();
    public static final String OPERATION_NAME_NOUN_TERRORISM_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounTerrorism.csv").toString();
    public static final String OPERATION_NAME_NOUN_UNDEFINED = Paths.get(
          "data/universe/contracts/randomOperationNameGenerator/nounUndefined.csv").toString();
    public static final String OPERATION_NAME_NOUN_UNDEFINED_USER = Paths.get(
          "userdata/data/universe/contracts/randomOperationNameGenerator/nounUndefined.csv").toString();
    // endregion Operation Names

    // endregion File Paths

    // startregion Important Dates
    public static final LocalDate CLAN_INVASION_FIRST_WAVE_BEGINS = LocalDate.of(3050, 3, 7);
    public static final LocalDate BATTLE_OF_TUKAYYID = LocalDate.of(3052, 5, 21);
    public static final LocalDate COMSTAR_SCHISM = LocalDate.of(3052, 9, 21);
    public static final LocalDate OPERATION_SCOUR_ENDS = LocalDate.of(3078, 1, 1);
    public static final LocalDate FORTRESS_REPUBLIC_START = LocalDate.of(3135, Month.NOVEMBER, 1);
    public static final LocalDate FORTRESS_REPUBLIC_END = LocalDate.of(3149, Month.JANUARY, 1);
    public static final LocalDate FORTRESS_REPUBLIC_TERRA_ONLY_END = LocalDate.of(3151, Month.JANUARY, 1);
    public static final LocalDate IS_INVASION_OF_HUNTRESS_START = LocalDate.of(3060, Month.FEBRUARY, 19);
    public static final LocalDate IS_INVASION_OF_HUNTRESS_END = LocalDate.of(3060, Month.APRIL, 9);
    /**
     * The invasion of Luthien kicks off the Jihad
     */
    public static final LocalDate JIHAD_START = LocalDate.of(3068, 1, 1);
    /**
     * The last WoB resistance on Terra is broken, and despite not being the formal end of the Jihad, heralds the end of
     * the worst fighting.
     */
    public static final LocalDate NOMINAL_JIHAD_END = LocalDate.of(3079, 2, 1);
    // endregion Important Dates

    // Iconography
    public static final String ADDED_SINCE_LAST_DEVELOPMENT = "<span style='color:#C344C3;'>\u2605</span>";
    public static final String ADDED_SINCE_LAST_MILESTONE = "<span style='color:#7FCF43;'>\u2606</span>";
}
