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
package mekhq.gui.dialog.markets.contractMarket;

import static megamek.client.ui.WrapLayout.wordWrap;
import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.gui.baseComponents.hud.HudStyle.ACCENT_BRIGHT;
import static mekhq.gui.baseComponents.hud.HudStyle.AMBER;
import static mekhq.gui.baseComponents.hud.HudStyle.BORDER;
import static mekhq.gui.baseComponents.hud.HudStyle.GROUND;
import static mekhq.gui.baseComponents.hud.HudStyle.SURFACE_DEEP;
import static mekhq.gui.baseComponents.hud.HudStyle.TEXT;
import static mekhq.gui.baseComponents.hud.HudStyle.hex;
import static mekhq.gui.baseComponents.hud.HudStyle.hudFont;
import static mekhq.gui.dialog.markets.contractMarket.ContractMarketFormatting.assessmentDifficulty;
import static mekhq.gui.dialog.markets.contractMarket.ContractMarketFormatting.compactMoney;
import static mekhq.gui.dialog.markets.contractMarket.ContractMarketFormatting.marketName;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import javax.swing.*;

import jakarta.annotation.Nullable;
import megamek.client.ui.preferences.JToggleButtonPreference;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.Money;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.ContractMarket;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationDifficulty;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationDifficulty.PlayerForceStrength;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractMarketAvailability;
import mekhq.campaign.mission.contract.contractGeneration.ContractSearchType;
import mekhq.campaign.mission.contract.io.ContractExchange;
import mekhq.campaign.mission.contract.utilities.ContractAcceptance;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.gui.FileDialogs;
import mekhq.gui.baseComponents.hud.Hud;
import mekhq.gui.baseComponents.hud.HudButton;
import mekhq.gui.baseComponents.hud.HudCheckBox;
import mekhq.gui.baseComponents.hud.HudModeSelector;
import mekhq.gui.baseComponents.hud.HudStyle;

/**
 * The Chaos contract market, drawn as a heads-up display in the style of the Oracle Console. A one-row command bar
 * holds the market's identity, the page selector and the player's reputation and funds; the pages are
 * {@link MarketOffersPage Offers} (a sortable board of offers beside the selected offer's dossier) and
 * {@link MarketComparePage Compare} (the offers side by side, with the strongest value in each row marked). The footer
 * holds the on-departure options and the Negotiate and Accept buttons, which act on the selected offer from either
 * page. A guide slides over the window, opened by its button or by itself the first time the market is opened.
 *
 * <p>The dialog keeps the market's state - the search type, the selected offer, the board's sort and which offers
 * are compared - and the pages read it through package-private accessors, rebuilding from it on {@link #refresh}.</p>
 *
 * @author Illiani
 * @since 0.51.01
 */
public class ChaosContractMarketDialog extends JDialog implements ContractMarketActions {
    private static final MMLogger LOGGER = MMLogger.create(ChaosContractMarketDialog.class);
    static final String RESOURCE_BUNDLE = "mekhq.resources.ChaosContractMarketDialog";

    private static final Dimension MINIMUM_SIZE = scaleForGUI(1040, 600);
    /** The opening size, until the player resizes it; held to the screen's usable area on smaller screens. */
    private static final Dimension DEFAULT_SIZE = scaleForGUI(1360, 870);
    private static final int GENERATED_OFFERS_PER_BATCH = 1;
    private static final int SHORTCUT_OFFERS = 9;

    /** The market's pages, in the order the page selector shows them. */
    enum MarketPage {
        OFFERS, COMPARE;

        String label() {
            return getTextAt(RESOURCE_BUNDLE, "page.contractMarket." + name());
        }

        /** @return the label of the page's guide button, such as "How the board works" */
        String guideLabel() {
            return getTextAt(RESOURCE_BUNDLE, "page.contractMarket." + name() + ".guide");
        }

        /** @return the resource-key prefix the page's guide is read from */
        String guidePrefix() {
            return "guide.contractMarket." + name().toLowerCase(Locale.ROOT) + ".";
        }
    }

    /** The orders the board can be sorted in. */
    enum MarketSort {
        BOARD, PROFIT, NET_PER_MONTH, PAY, DANGER, NEAREST;

        String label() {
            return getTextAt(RESOURCE_BUNDLE, "sort.contractMarket." + name());
        }

        String toolTip() {
            return getTextAt(RESOURCE_BUNDLE, "sort.contractMarket." + name() + ".tooltip");
        }
    }

    private final transient Campaign campaign;
    private final JFrame parent;
    private final LocalDate currentDate;
    private final transient ContractMarket contractMarket;
    private final transient List<AbstractContract> contracts = new ArrayList<>();
    private final transient Map<UUID, ContractProfitEstimate> estimates = new HashMap<>();
    private final Set<UUID> excludedFromComparison = new HashSet<>();
    private final boolean hideContractType;
    private transient ContractSearchType searchType;
    private transient AbstractContract selected;
    private MarketSort sort = MarketSort.BOARD;
    private MarketPage page = MarketPage.OFFERS;
    private transient AbstractContract acceptedContract;

    /**
     * On-departure automation options the player toggles before accepting an offer. They persist across refreshes; the
     * mothball and travel options remember the player's last choice in preferences (see {@link #setPreferences()}).
     */
    private final HudCheckBox mothballOnDepartureCheckbox = buildOptionCheckbox("checkbox.contractMarket.mothball",
          "checkbox.contractMarket.mothball.tooltip");
    private final HudCheckBox travelToSystemCheckbox = buildOptionCheckbox("checkbox.contractMarket.travel",
          "checkbox.contractMarket.travel.tooltip");
    /** Only shown (and only meaningful) when the campaign uses StratCon; unticked leaves the contract without one. */
    private final HudCheckBox useStratConCheckbox = buildOptionCheckbox("checkbox.contractMarket.stratcon",
          "checkbox.contractMarket.stratcon.tooltip");

    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pageHolder = new JPanel(pageLayout);
    private HudModeSelector<MarketPage> pageSelector;
    private MarketOffersPage offersPage;
    private MarketComparePage comparePage;
    private JLabel selectedLabel;
    private HudButton acceptButton;
    private HudButton negotiateButton;
    private MarketGuide guide;
    private HudButton guideButton;

    /**
     * Constructs and shows the contract market backed by the player force's {@link ContractMarket}.
     *
     * <p>The board shows the offers stored under the campaign's default {@link ContractSearchType}; switching type on
     * the board swaps to that type's offers (see {@link #loadOffersForSearchType()}).</p>
     *
     * @param campaign the active campaign
     *
     * @author Illiani
     * @since 0.51.01
     */
    public ChaosContractMarketDialog(Campaign campaign) {
        super(campaign.getGUI().getFrame(), true);
        this.campaign = campaign;
        this.parent = campaign.getGUI().getFrame();
        this.currentDate = campaign.getLocalDate();
        this.contractMarket = campaign.getPlayerForce().getContractMarket();
        this.searchType = defaultSearchType(campaign);
        this.hideContractType = campaign.getCampaignOptions().get(CampaignOption.HIDE_CONTRACT_TYPE)
                                      && campaign.getCampaignOptions().get(CampaignOption.USE_OPERATION_CODENAMES);
        loadOffersForSearchType();

        initializeComponents();
    }

    /**
     * Returns the offer the player accepted, or {@code null} if they closed the market without accepting one.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public AbstractContract getAcceptedContract() {
        return acceptedContract;
    }

    // region Layout

    private void initializeComponents() {
        setTitle(getTextAt(RESOURCE_BUNDLE, "title.contractMarket"));

        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(true);
        content.setBackground(GROUND);

        offersPage = new MarketOffersPage(this);
        comparePage = new MarketComparePage(this);
        pageHolder.setOpaque(true);
        pageHolder.setBackground(GROUND);
        pageHolder.add(offersPage.getComponent(), MarketPage.OFFERS.name());
        pageHolder.add(comparePage.getComponent(), MarketPage.COMPARE.name());

        content.add(buildCommandBar(), BorderLayout.NORTH);
        content.add(pageHolder, BorderLayout.CENTER);
        content.add(buildFooter(), BorderLayout.SOUTH);
        setContentPane(content);

        guide = new MarketGuide(this);
        installKeyBindings(content);
        refresh(true);

        setMinimumSize(MINIMUM_SIZE);
        pack();
        setSize(openingSize()); // Default opening size; saved preferences (below) override it on later opens
        setLocationRelativeTo(parent);
        setPreferences(); // Must be before setVisible

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                maybeOpenGuide();
            }
        });
        setVisible(true); // Should always be last
    }

    private JPanel buildCommandBar() {
        JPanel bar = new JPanel(new BorderLayout(scaleForGUI(20), 0));
        bar.setOpaque(true);
        bar.setBackground(GROUND);
        bar.setBorder(BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(0, 0, scaleForGUI(1), 0, BORDER),
              BorderFactory.createEmptyBorder(scaleForGUI(10), scaleForGUI(14), scaleForGUI(10), scaleForGUI(14))));

        // getCurrentSystem() is null when the player force has no known location (e.g. in transit), so fall back to a
        // placeholder rather than dereferencing it.
        PlanetarySystem currentSystem = campaign.getCurrentSystem();
        String locationName = currentSystem != null
                                    ? currentSystem.getName(currentDate)
                                    : getTextAt(RESOURCE_BUNDLE, "header.contractMarket.location.unknown");
        JPanel identity = Hud.column();
        identity.add(HudStyle.leftAligned(Hud.eyebrow(getFormattedTextAt(RESOURCE_BUNDLE,
              "header.contractMarket.eyebrow",
              locationName,
              MekHQ.getMHQOptions().getDisplayFormattedDate(currentDate)))));
        identity.add(Box.createVerticalStrut(scaleForGUI(2)));
        JLabel title = new JLabel(getTextAt(RESOURCE_BUNDLE, "title.contractMarket").toUpperCase(Locale.ROOT));
        title.setForeground(ACCENT_BRIGHT);
        title.setFont(hudFont(Font.BOLD, 1.2f, 0.16f));
        identity.add(HudStyle.leftAligned(title));

        pageSelector = new HudModeSelector<>(MarketPage.class, MarketPage::label, this::showPage);
        pageSelector.setSelected(MarketPage.OFFERS);
        JPanel selectorHolder = Hud.transparentPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        selectorHolder.add(pageSelector);

        boolean useChaosReputation = campaign.getCampaignOptions().get(CampaignOption.USE_CHAOS_REPUTATION);
        int reputation = campaign.getPlayerForce().getReputationRating(useChaosReputation);
        JPanel reputationReadout = MarketHud.readout(getTextAt(RESOURCE_BUNDLE, "readout.contractMarket.reputation"),
              Integer.toString(reputation), AMBER, SURFACE_DEEP);
        reputationReadout.setToolTipText(Hud.wrapToolTip(getTextAt(RESOURCE_BUNDLE,
              "readout.contractMarket.reputation.tooltip")));
        Money balance = campaign.getPlayerForce().getFinances().getBalance();
        JPanel fundsReadout = MarketHud.readout(getTextAt(RESOURCE_BUNDLE, "readout.contractMarket.funds"),
              compactMoney(balance), TEXT, SURFACE_DEEP);
        fundsReadout.setToolTipText(getFormattedTextAt(RESOURCE_BUNDLE, "readout.contractMarket.funds.tooltip",
              balance.toAmountAndSymbolString()));

        guideButton = new HudButton("", false, true);
        guideButton.addActionListener(event -> openGuide());
        refreshGuideButton();

        JPanel readouts = Hud.transparentPanel(null);
        readouts.setLayout(new BoxLayout(readouts, BoxLayout.X_AXIS));
        readouts.add(reputationReadout);
        readouts.add(Box.createHorizontalStrut(scaleForGUI(6)));
        readouts.add(fundsReadout);
        readouts.add(Box.createHorizontalStrut(scaleForGUI(10)));
        readouts.add(guideButton);

        bar.add(identity, BorderLayout.WEST);
        bar.add(selectorHolder, BorderLayout.CENTER);
        bar.add(readouts, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(scaleForGUI(16), scaleForGUI(8)));
        footer.setOpaque(true);
        footer.setBackground(SURFACE_DEEP);
        footer.setBorder(BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(scaleForGUI(1), 0, 0, 0, BORDER),
              BorderFactory.createEmptyBorder(scaleForGUI(8), scaleForGUI(14), scaleForGUI(8), scaleForGUI(14))));

        JPanel options = Hud.transparentPanel(null);
        options.setLayout(new BoxLayout(options, BoxLayout.X_AXIS));
        options.add(HudStyle.keyLabel(getTextAt(RESOURCE_BUNDLE, "footer.contractMarket.options")
                                            .toUpperCase(Locale.ROOT)));
        options.add(Box.createHorizontalStrut(scaleForGUI(12)));
        options.add(mothballOnDepartureCheckbox);
        // The estimates cost the journey out with or without the units mothballed for it, so they follow this choice,
        // including when it is restored from preferences after the board is first drawn.
        mothballOnDepartureCheckbox.addItemListener(event -> {
            estimates.clear();
            refresh(true);
        });
        options.add(Box.createHorizontalStrut(scaleForGUI(14)));
        options.add(travelToSystemCheckbox);
        // The StratCon opt-out is only relevant when the campaign is running StratCon at all.
        if (campaign.getCampaignOptions().isUseStratCon()) {
            options.add(Box.createHorizontalStrut(scaleForGUI(14)));
            options.add(useStratConCheckbox);
            // A contract played without StratCon projects its combat bonus from the scenarios the player declares, so
            // the estimates follow this choice too.
            useStratConCheckbox.addItemListener(event -> {
                estimates.clear();
                refresh(true);
            });
        }

        selectedLabel = Hud.hint("");
        negotiateButton = new HudButton(getTextAt(RESOURCE_BUNDLE, "button.contractMarket.negotiate")
                                              .toUpperCase(Locale.ROOT), false);
        negotiateButton.addActionListener(event -> {
            if (selected != null) {
                negotiate(selected);
            }
        });
        acceptButton = new HudButton(getTextAt(RESOURCE_BUNDLE, "button.contractMarket.accept")
                                           .toUpperCase(Locale.ROOT), true);
        acceptButton.addActionListener(event -> {
            if (selected != null) {
                accept(selected);
            }
        });
        HudButton close = new HudButton(getTextAt(RESOURCE_BUNDLE, "button.contractMarket.close")
                                              .toUpperCase(Locale.ROOT), false);
        close.addActionListener(event -> dispose());
        // Not tied to the selected offer, so it sits apart from the buttons that act on it.
        HudButton shellContract = new HudButton(getTextAt(RESOURCE_BUNDLE, "button.contractMarket.shellContract")
                                                      .toUpperCase(Locale.ROOT), false);
        // A GM tool, like creating an offer by hand: armed only in GM mode, with a tooltip saying why when it is not.
        shellContract.setArmed(isGM());
        shellContract.setToolTipText(Hud.wrapToolTip(MarketOffersPage.gmToolTip(isGM(),
              "button.contractMarket.shellContract.tooltip")));
        shellContract.addActionListener(event -> createShellContract());

        JPanel actions = Hud.transparentPanel(null);
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        actions.add(shellContract);
        actions.add(Box.createHorizontalStrut(scaleForGUI(16)));
        actions.add(selectedLabel);
        actions.add(Box.createHorizontalStrut(scaleForGUI(10)));
        actions.add(negotiateButton);
        actions.add(Box.createHorizontalStrut(scaleForGUI(8)));
        actions.add(acceptButton);
        actions.add(Box.createHorizontalStrut(scaleForGUI(8)));
        actions.add(close);

        // The on-accepting choices get their own row above the action buttons, so neither row is squeezed on narrow
        // windows.
        JPanel optionsRow = Hud.transparentPanel(new BorderLayout());
        optionsRow.add(options, BorderLayout.WEST);
        JPanel actionsRow = Hud.transparentPanel(new BorderLayout());
        actionsRow.add(actions, BorderLayout.EAST);

        footer.add(optionsRow, BorderLayout.NORTH);
        footer.add(actionsRow, BorderLayout.SOUTH);
        return footer;
    }

    private void installKeyBindings(JComponent root) {
        // Number keys pick an offer in the order on screen: the board's, or the compared columns' on the comparison, so
        // a key never selects an offer the comparison hides. C switches between the board and the comparison.
        for (int number = 1; number <= SHORTCUT_OFFERS; number++) {
            final int index = number - 1;
            String name = "offer" + number;
            root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke((char) ('0' + number)),
                  name);
            root.getActionMap().put(name, new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent event) {
                    List<AbstractContract> ordered = page == MarketPage.COMPARE
                                                           ? comparedContracts()
                                                           : sortedContracts();
                    if (!guide.isOpen() && index < ordered.size()) {
                        select(ordered.get(index));
                    }
                }
            });
        }
        AbstractAction togglePage = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!guide.isOpen()) {
                    showPage(page == MarketPage.OFFERS ? MarketPage.COMPARE : MarketPage.OFFERS);
                }
            }
        };
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke('c'), "togglePage");
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke('C'), "togglePage");
        root.getActionMap().put("togglePage", togglePage);

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
              "closeGuide");
        root.getActionMap().put("closeGuide", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                closeGuide();
            }
        });
    }

    // endregion Layout

    // region State and refresh

    /**
     * Brings every part of the window up to date with the market's state. Only the page on screen is rebuilt; the
     * other is rebuilt when it is next shown.
     *
     * @param rebuildDossier {@code true} to rebuild the selected offer's dossier even if the selection is unchanged, as
     *                       after its terms were negotiated or edited
     */
    void refresh(boolean rebuildDossier) {
        List<AbstractContract> ordered = sortedContracts();
        if ((selected == null || !contracts.contains(selected)) && !ordered.isEmpty()) {
            selected = ordered.getFirst();
        } else if (ordered.isEmpty()) {
            selected = null;
        }
        Set<UUID> offerIds = new HashSet<>();
        for (AbstractContract contract : contracts) {
            offerIds.add(contract.getId());
        }
        excludedFromComparison.retainAll(offerIds);

        pageSelector.setModeLabel(MarketPage.OFFERS, pageLabel(MarketPage.OFFERS, contracts.size()));
        pageSelector.setModeLabel(MarketPage.COMPARE, pageLabel(MarketPage.COMPARE, comparedContracts().size()));

        selectedLabel.setText(selected == null
                                    ? getTextAt(RESOURCE_BUNDLE, "footer.contractMarket.selected.none")
                                    : getFormattedTextAt(RESOURCE_BUNDLE, "footer.contractMarket.selected",
                                          marketName(selected)));
        acceptButton.setArmed(selected != null);
        negotiateButton.setArmed(selected != null);

        if (page == MarketPage.OFFERS) {
            offersPage.refresh(rebuildDossier);
        } else {
            comparePage.refresh();
        }
    }

    private static String pageLabel(MarketPage marketPage, int count) {
        return "<html>" + Hud.escape(marketPage.label().toUpperCase(Locale.ROOT))
                     + "&nbsp;&nbsp;<span style='color:" + hex(ACCENT_BRIGHT) + "'>" + count + "</span></html>";
    }

    void showPage(MarketPage newPage) {
        closeGuide();
        page = newPage;
        pageSelector.setSelected(newPage);
        pageLayout.show(pageHolder, newPage.name());
        refreshGuideButton();
        refresh(newPage == MarketPage.OFFERS);
        maybeOpenGuide();
    }

    Campaign campaign() {
        return campaign;
    }

    LocalDate currentDate() {
        return currentDate;
    }

    boolean isContractTypeHidden() {
        return hideContractType;
    }

    boolean isGM() {
        return campaign.isGM();
    }

    boolean isMarketDisabled() {
        return campaign.getCampaignOptions().get(CampaignOption.CONTRACT_MARKET_METHOD).isNone();
    }

    @Nullable AbstractContract selected() {
        return selected;
    }

    /**
     * Selects an offer: its dossier is shown on the board, its column is marked on the comparison, and the footer's
     * Negotiate and Accept buttons act on it.
     */
    void select(AbstractContract contract) {
        if (contract == selected) {
            return;
        }
        selected = contract;
        refresh(false);
    }

    ContractSearchType searchType() {
        return searchType;
    }

    List<ContractSearchType> allowedSearchTypes() {
        return allowedSearchTypes(campaign);
    }

    /**
     * Switches the search type and shows that type's offers from the {@link ContractMarket}. Types whose generation is
     * not yet implemented (pirate, government, tournament) have empty maps, so the board falls to its empty state until
     * their generation lands.
     *
     * @author Illiani
     * @since 0.51.01
     */
    void changeSearchType(ContractSearchType newType) {
        if (newType == searchType) {
            return;
        }
        searchType = newType;
        selected = null;
        loadOffersForSearchType();
        refresh(true);
    }

    MarketSort sort() {
        return sort;
    }

    void setSort(MarketSort newSort) {
        sort = newSort;
        refresh(false);
    }

    /**
     * @return the offers in the board's current order; ties keep the market's own order
     */
    List<AbstractContract> sortedContracts() {
        List<AbstractContract> ordered = new ArrayList<>(contracts);
        Comparator<AbstractContract> comparator = switch (sort) {
            case BOARD -> null;
            case PROFIT -> Comparator.comparing((AbstractContract contract) ->
                                                      estimate(contract).getNetWithCombatPay()).reversed();
            case NET_PER_MONTH -> Comparator.comparing((AbstractContract contract) ->
                                                             estimate(contract).getNetPerMonth()).reversed();
            case PAY -> Comparator.comparing(AbstractContract::getTotalPay).reversed();
            case DANGER -> Comparator.comparingInt(ContractMarketFormatting::assessmentDifficulty);
            // An offer with no route cannot be reached, so it sorts after every offer that can.
            case NEAREST -> Comparator.comparingInt(contract -> estimate(contract).hasRoute()
                                                                      ? estimate(contract).transitDays()
                                                                      : Integer.MAX_VALUE);
        };
        if (comparator != null) {
            ordered.sort(comparator);
        }
        return ordered;
    }

    /** @return the offers turned on for comparison, in the board's current order */
    List<AbstractContract> comparedContracts() {
        return sortedContracts().stream().filter(this::isCompared).toList();
    }

    boolean isCompared(AbstractContract contract) {
        return !excludedFromComparison.contains(contract.getId());
    }

    void setCompared(AbstractContract contract, boolean compared) {
        if (compared) {
            excludedFromComparison.remove(contract.getId());
        } else {
            excludedFromComparison.add(contract.getId());
            // Accept and Negotiate act on the selection, so it moves to an offer still on the page rather than staying
            // on one with no column.
            if (contract == selected) {
                List<AbstractContract> stillCompared = comparedContracts();
                if (!stillCompared.isEmpty()) {
                    selected = stillCompared.getFirst();
                }
            }
        }
        refresh(false);
    }

    /**
     * Returns the offer's profit estimate, computed once and kept until the offer's terms or the mothball on departure
     * or StratCon choices change. Estimating plots the jump path to the target, so it is too slow to repeat every time a row or cell
     * is drawn.
     */
    ContractProfitEstimate estimate(AbstractContract contract) {
        return estimates.computeIfAbsent(contract.getId(),
              id -> ContractProfitEstimate.estimate(campaign, contract, isMothballOnDepartureSelected(),
                    isUseStratConSelected()));
    }

    /**
     * Mirrors the active search type's {@link ContractMarket} map into the visible {@link #contracts} list. The market
     * is populated by the monthly refresh ({@link ChaosContractMarketAvailability#processNewMonth(Campaign)}), so the
     * dialog only displays whatever offers are currently available - an empty board is a valid state.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void loadOffersForSearchType() {
        contracts.clear();
        contracts.addAll(contractMarket.getContracts(searchType).values());
        // Measured at most once, and only if an offer needs rating: it is the costly part of the rating.
        PlayerForceStrength playerForceStrength = null;
        for (AbstractContract contract : contracts) {
            // The cached difficulty is not saved, so an offer loaded from a save has none until it is worked out here;
            // otherwise every offer would read as an even fight and the Danger sort would do nothing.
            if (contract.getCachedContractDifficulty() < 1) {
                if (playerForceStrength == null) {
                    playerForceStrength = ChaosContractDeterminationDifficulty.measurePlayerForce(campaign);
                }
                contract.setCachedContractDifficulty(
                      ChaosContractDeterminationDifficulty.calculateContractDifficulty(campaign, contract,
                            playerForceStrength));
            }
        }
    }

    // endregion State and refresh

    // region Actions

    /**
     * Commits the offer to the campaign via {@link ContractAcceptance}, honoring the player's on-departure and StratCon
     * checkbox choices. If the player cancels at the confirmation nag the market stays open; otherwise the accepted
     * offer is recorded and the dialog closes.
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Override
    public void accept(AbstractContract contract) {
        boolean accepted = ContractAcceptance.accept(campaign,
              contract,
              searchType,
              isUseStratConSelected(),
              isMothballOnDepartureSelected(),
              isTravelToSystemSelected());
        if (!accepted) {
            return;
        }

        LOGGER.info("Contract accepted from market: {}", contract.getName());
        this.acceptedContract = contract;
        dispose();
    }

    /**
     * Opens the negotiation table for the offer. The contract's terms, pay, and rented facilities are updated in place,
     * and not only on confirmation: a re-negotiation commits its result at once, even if the player then cancels. So
     * the offer's estimate and dossier are always rebuilt once the table closes.
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Override
    public void negotiate(AbstractContract contract) {
        new ContractNegotiationDialog(campaign, contract);
        estimates.remove(contract.getId());
        refresh(true);
    }

    /**
     * Removes a single offer from the board and refreshes the dialog.
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Override
    public void delete(AbstractContract contract) {
        contractMarket.removeContract(searchType, contract);
        contracts.remove(contract);
        estimates.remove(contract.getId());
        if (contract == selected) {
            selected = null;
        }
        refresh(true);
    }

    /**
     * Opens the GM editor for the offer. If the GM confirms changes, the contract is updated in place, so its estimate
     * and dossier are rebuilt to reflect them.
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Override
    public void edit(AbstractContract contract) {
        ContractEditorDialog editor = new ContractEditorDialog(campaign, contract);
        if (editor.wasConfirmed()) {
            estimates.remove(contract.getId());
            refresh(true);
        }
    }

    /**
     * Clears every offer from the board and refreshes the dialog to the empty state.
     *
     * @author Illiani
     * @since 0.51.01
     */
    void deleteAllContracts() {
        contractMarket.getContracts(searchType).clear();
        contracts.clear();
        estimates.clear();
        selected = null;
        refresh(true);
    }

    /**
     * Generates a fresh batch of offers and adds them to the board.
     *
     * <p>This is a GM tool, so it uses the same generator the market will eventually call, in GM mode, and simply
     * appends whatever valid contracts come back (a batch can legitimately be smaller than requested, or empty, if the
     * generator cannot place a contract). The first newly generated offer is selected so the result is visible.</p>
     *
     * @author Illiani
     * @since 0.51.01
     */
    void generateNewContracts() {
        List<AbstractContract> generated = ChaosContractMarketAvailability.generateOffers(campaign,
              GENERATED_OFFERS_PER_BATCH, true, searchType);
        if (generated.isEmpty()) {
            LOGGER.info("Generate-new produced no valid contracts.");
            return;
        }

        Map<UUID, AbstractContract> marketOffers = contractMarket.getContracts(searchType);
        for (AbstractContract contract : generated) {
            marketOffers.put(contract.getId(), contract);
        }
        loadOffersForSearchType();
        selected = generated.getFirst();
        refresh(true);
    }

    /**
     * Opens the GM editor on a fresh, fully-defaulted contract. If the GM confirms, the new offer is added to the
     * search type's market the GM chose and shown on the board.
     *
     * @author Illiani
     * @since 0.51.01
     */
    void createNewContract() {
        AbstractContract contract = NewContractFactory.createBlank(campaign);
        ContractEditorDialog editor = new ContractEditorDialog(campaign, contract, searchType);
        if (!editor.wasConfirmed()) {
            return;
        }

        ContractSearchType bucket = editor.getSelectedSearchType();
        contractMarket.addContract(bucket, contract);

        // Switch the board to the bucket the GM chose so the new offer is visible.
        searchType = bucket;
        loadOffersForSearchType();
        selected = contract;
        refresh(true);
    }

    /**
     * Copies the offer to the clipboard as a Discord message (see {@link ContractDiscordFormatter}), as it reads in
     * its dossier.
     *
     * @return {@code true} if the clipboard took the text, {@code false} if another application was holding it
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Override
    public boolean copyForDiscord(AbstractContract contract) {
        String message = ContractDiscordFormatter.format(readout(contract));
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(message), null);
            return true;
        } catch (IllegalStateException ex) {
            LOGGER.warn(ex, "The clipboard was unavailable; the offer was not copied.");
            return false;
        }
    }

    /**
     * Lets the player choose offers on the board and export them, either as a contract file another campaign can
     * import ({@link ContractExchange}) or as a PDF to read ({@link ContractPdfExporter}).
     *
     * @author Illiani
     * @since 0.51.01
     */
    void exportOffers() {
        if (contracts.isEmpty()) {
            return;
        }
        ContractExportDialog exportDialog = new ContractExportDialog(this, sortedContracts());
        List<AbstractContract> chosen = exportDialog.getSelectedOffers();
        if (!exportDialog.wasConfirmed() || chosen.isEmpty()) {
            return;
        }

        try {
            if (exportDialog.getSelectedFormat() == ContractExportDialog.ExportFormat.PDF) {
                Optional<File> file = FileDialogs.saveContractsPDF(parent, campaign);
                if (file.isEmpty()) {
                    return;
                }
                List<ContractReadout> readouts = chosen.stream().map(this::readout).toList();
                ContractPdfExporter.export(file.get(), campaign.getPlayerForce().getName(),
                      MekHQ.getMHQOptions().getDisplayFormattedDate(currentDate), searchTypeLabel(searchType),
                      readouts);
                LOGGER.info("Exported {} contract offers to PDF {}", chosen.size(), file.get());
            } else {
                Optional<File> file = FileDialogs.saveContracts(parent, campaign);
                if (file.isEmpty()) {
                    return;
                }
                List<ContractExchange.ExportEntry> entries = chosen.stream()
                                                                   .map(contract -> new ContractExchange.ExportEntry(
                                                                         contract, searchType))
                                                                   .toList();
                ContractExchange.exportOffers(file.get(), entries);
                LOGGER.info("Exported {} contract offers to {}", chosen.size(), file.get());
            }
        } catch (IOException ex) {
            LOGGER.error(ex, "Unable to export contract offers");
            showMessage(getTextAt(RESOURCE_BUNDLE, "export.contractMarket.failed"), JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Reads a contract file exported by another campaign and adds its offers to this campaign's market. Each offer goes
     * on the board it was listed on, where this campaign may use that board, and otherwise on the board on screen (see
     * {@link ContractImportPlan}). Offers that were moved to another board, or could not be imported, are listed for
     * the player afterwards.
     *
     * @author Illiani
     * @since 0.51.01
     */
    void importOffers() {
        Optional<File> file = FileDialogs.openContracts(parent);
        if (file.isEmpty()) {
            return;
        }

        ContractExchange.ImportResult result;
        try {
            result = ContractExchange.importOffers(file.get(), campaign);
        } catch (IOException ex) {
            LOGGER.error(ex, "Unable to import contract offers from {}", file.get());
            showMessage(getTextAt(RESOURCE_BUNDLE, "import.contractMarket.failed"), JOptionPane.ERROR_MESSAGE);
            return;
        }

        ContractImportPlan plan = ContractImportPlan.of(campaign, result, allowedSearchTypes(), searchType);
        AbstractContract firstOnThisBoard = null;
        AbstractContract firstElsewhere = null;
        ContractSearchType firstElsewhereBoard = null;
        for (ContractImportPlan.Placement placement : plan.placements()) {
            ContractSearchType board = placement.board();
            AbstractContract contract = placement.contract();
            contractMarket.addContract(board, contract);
            if (board == searchType) {
                firstOnThisBoard = firstOnThisBoard == null ? contract : firstOnThisBoard;
            } else if (firstElsewhere == null) {
                firstElsewhere = contract;
                firstElsewhereBoard = board;
            }
        }

        // Show an imported offer: on the board on screen if any landed there, or else on the board the first went to.
        if (firstOnThisBoard == null && firstElsewhere != null) {
            searchType = firstElsewhereBoard;
            firstOnThisBoard = firstElsewhere;
        }
        loadOffersForSearchType();
        if (firstOnThisBoard != null) {
            selected = firstOnThisBoard;
        }
        refresh(true);

        List<ContractImportPlan.Placement> moved = plan.placements()
                                                     .stream()
                                                     .filter(ContractImportPlan.Placement::wasMoved)
                                                     .toList();
        LOGGER.info("Imported {} contract offers from {} ({} moved to another board, {} skipped)",
              plan.placements().size(), file.get(), moved.size(), plan.skipped().size());
        showMessage(importSummary(plan, moved),
              plan.skipped().isEmpty() && moved.isEmpty()
                    ? JOptionPane.INFORMATION_MESSAGE
                    : JOptionPane.WARNING_MESSAGE);
    }

    private static String importSummary(ContractImportPlan plan, List<ContractImportPlan.Placement> moved) {
        String separator = getTextAt(RESOURCE_BUNDLE, "value.contractMarket.separator");
        StringBuilder summary = new StringBuilder(getFormattedTextAt(RESOURCE_BUNDLE,
              "import.contractMarket.summary", plan.placements().size()));
        if (!moved.isEmpty()) {
            summary.append("<br><br>")
                  .append(getFormattedTextAt(RESOURCE_BUNDLE, "import.contractMarket.moved", moved.size()))
                  .append("<ul>");
            for (ContractImportPlan.Placement placement : moved) {
                summary.append("<li>")
                      .append(Hud.escape(offerName(placement.contract().getName())))
                      .append(separator)
                      .append(getFormattedTextAt(RESOURCE_BUNDLE, "import.contractMarket.moved.entry",
                            searchTypeLabel(placement.listedBoard()), searchTypeLabel(placement.board())))
                      .append("</li>");
            }
            summary.append("</ul>");
        }
        if (!plan.skipped().isEmpty()) {
            summary.append("<br><br>")
                  .append(getFormattedTextAt(RESOURCE_BUNDLE, "import.contractMarket.skipped",
                        plan.skipped().size()))
                  .append("<ul>");
            for (ContractExchange.SkippedOffer skipped : plan.skipped()) {
                summary.append("<li>")
                      .append(Hud.escape(offerName(skipped.name())))
                      .append(separator)
                      .append(getTextAt(RESOURCE_BUNDLE, "import.contractMarket.skipped." + skipped.reason().name()))
                      .append("</li>");
            }
            summary.append("</ul>");
        }
        return "<html>" + summary + "</html>";
    }

    private static String offerName(String name) {
        return name.isBlank() ? getTextAt(RESOURCE_BUNDLE, "import.contractMarket.unnamed") : name;
    }

    private void showMessage(String message, int messageType) {
        JOptionPane.showMessageDialog(this, message, getTextAt(RESOURCE_BUNDLE, "exchange.contractMarket.title"),
              messageType);
    }

    /** The offer's dossier as plain text, for the exports. */
    private ContractReadout readout(AbstractContract contract) {
        return ContractReadout.of(campaign, contract, estimate(contract), currentDate, hideContractType);
    }

    /**
     * Opens the shell contract dialog, where the player enters a contract's basics themselves. A shell contract never
     * passes through the board: confirming adds it to the campaign as an active mission straight away, so it is
     * recorded as the accepted contract and the market closes, as it does after accepting an offer. The on-departure
     * options do not apply, as a shell contract runs no contract automation. A GM tool, so only available in GM mode.
     *
     * @author Illiani
     * @since 0.51.01
     */
    void createShellContract() {
        if (!isGM()) {
            return;
        }

        closeGuide();
        ShellContractDialog dialog = new ShellContractDialog(this, campaign, null);
        if (!dialog.wasConfirmed()) {
            return;
        }

        LOGGER.info("Shell contract created from market: {}", dialog.getContract().getName());
        this.acceptedContract = dialog.getContract();
        dispose();
    }

    // endregion Actions

    // region Search types

    /**
     * The search type a campaign defaults to: mercenary or pirate bands default to their own type, and every other
     * (government) campaign can only look for government contracts.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static ContractSearchType defaultSearchType(Campaign campaign) {
        Faction faction = campaign.getPlayerForce().getFaction();
        if (faction.isPirateOrBanditCaste()) {
            return ContractSearchType.PIRATE;
        }
        if (faction.isMercenary()) {
            return ContractSearchType.MERCENARY;
        }
        return ContractSearchType.GOVERNMENT;
    }

    /**
     * The search types a campaign may choose between. Acts of piracy ({@link ContractSearchType#PIRATE}) are reserved
     * for pirate bands. Mercenary commands may look for mercenary work or the tournament circuit; every other
     * (government) campaign is limited to government orders.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static List<ContractSearchType> allowedSearchTypes(Campaign campaign) {
        Faction faction = campaign.getPlayerForce().getFaction();
        if (faction.isPirateOrBanditCaste()) {
            return List.of(ContractSearchType.PIRATE);
        }
        if (faction.isMercenary()) {
            return List.of(ContractSearchType.MERCENARY, ContractSearchType.TOURNAMENT);
        }
        return List.of(ContractSearchType.GOVERNMENT);
    }

    static String searchTypeLabel(ContractSearchType type) {
        return getTextAt(RESOURCE_BUNDLE, "searchType.contractMarket." + type.name());
    }

    // endregion Search types

    // region Guide

    /** Opens the guide for the page on screen, marking it seen so it does not open by itself again. */
    private void openGuide() {
        ContractMarketGuidePreferences.getInstance().setGuideSeen(page.guidePrefix(), true);
        guide.open(page.guidePrefix());
    }

    /** Opens the page's guide by itself the first time the player sees the page. */
    private void maybeOpenGuide() {
        if (isShowing() && ContractMarketGuidePreferences.getInstance().shouldAutoOpen(page.guidePrefix())) {
            openGuide();
        }
    }

    private void refreshGuideButton() {
        guideButton.setText(getFormattedTextAt(RESOURCE_BUNDLE, "button.contractMarket.guide", page.guideLabel())
                                  .toUpperCase(Locale.ROOT));
    }

    private void closeGuide() {
        if (guide != null) {
            guide.close();
        }
    }

    // endregion Guide

    // region Departure options

    /**
     * Builds a persistent automation checkbox from its label and tooltip resource keys. It starts ticked; saved
     * preferences then restore the player's last choice.
     *
     * @param labelKey   resource key of the checkbox label
     * @param tooltipKey resource key of the checkbox tooltip
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static HudCheckBox buildOptionCheckbox(String labelKey, String tooltipKey) {
        HudCheckBox checkbox = new HudCheckBox(getTextAt(RESOURCE_BUNDLE, labelKey));
        checkbox.setSelected(true);
        checkbox.setToolTipText(wordWrap(getTextAt(RESOURCE_BUNDLE, tooltipKey)));
        checkbox.setAlignmentY(Component.CENTER_ALIGNMENT);
        return checkbox;
    }

    /**
     * @return {@code true} if the player wants eligible units mothballed on departure when the accepted contract begins
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isMothballOnDepartureSelected() {
        return mothballOnDepartureCheckbox.isSelected();
    }

    /**
     * @return {@code true} if the player wants to automatically travel to the contract's system when the accepted
     *       contract begins
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isTravelToSystemSelected() {
        return travelToSystemCheckbox.isSelected();
    }

    /**
     * @return {@code true} if the accepted contract should use StratCon (only meaningful when the campaign uses
     *       StratCon; when {@code false} the contract keeps a {@code null} StratCon campaign state)
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isUseStratConSelected() {
        return useStratConCheckbox.isSelected();
    }

    // endregion Departure options

    /** @return the default size, made no larger than the screen's usable area (the space outside any taskbar) */
    private static Dimension openingSize() {
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        return new Dimension(Math.min(DEFAULT_SIZE.width, usable.width), Math.min(DEFAULT_SIZE.height, usable.height));
    }

    /**
     * This override forces the preferences for this class to be tracked in MekHQ instead of MegaMek. Besides the
     * window bounds, it remembers the mothball and travel on-departure checkboxes between opens.
     */
    private void setPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(ChaosContractMarketDialog.class);
            setName("ChaosContractMarketDialog");
            preferences.manage(new JWindowPreference(this));

            mothballOnDepartureCheckbox.setName("mothballOnDepartureCheckbox");
            preferences.manage(new JToggleButtonPreference(mothballOnDepartureCheckbox));
            travelToSystemCheckbox.setName("travelToSystemCheckbox");
            preferences.manage(new JToggleButtonPreference(travelToSystemCheckbox));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    /** @return the difficulty of an offer, for tooltips that explain its ring colour */
    static String difficultyToolTip(AbstractContract contract) {
        return getFormattedTextAt(RESOURCE_BUNDLE, "board.contractMarket.difficulty.tooltip",
              ContractMarketFormatting.assessmentLabel(contract), assessmentDifficulty(contract));
    }
}
