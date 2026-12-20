/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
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
package mekhq.gui;

import static mekhq.campaign.dailyReportLog.DailyReportLog.REPORT_LINEBREAK;
import static mekhq.campaign.enums.DailyReportType.AGGREGATE;
import static mekhq.campaign.enums.DailyReportType.SKILL_CHECKS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.Reader;
import java.time.LocalDate;
import java.util.List;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;

import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.dailyReportLog.DailyReportLog;
import mekhq.campaign.events.ReportEvent;
import mekhq.gui.dialog.AdvanceDaysDialog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DailyReportLogPanelTest {
    @Test
    void largeLogAndIncrementalEntriesHaveSeparateParagraphsWithoutSplittingEmbeddedBreaks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CampaignGUI gui = mock(CampaignGUI.class);
            DailyReportLogPanel panel = new DailyReportLogPanel(gui);
            DailyReportLog log = new DailyReportLog();
            for (int i = 0; i < 500; i++) {
                log.add(SKILL_CHECKS, "<b>Roll " + i + "</b>");
            }
            panel.updateLog(log, SKILL_CHECKS);
            HTMLDocument document = (HTMLDocument) panel.getTxtLog().getDocument();
            String initial = text(document);
            assertNotSame(document.getParagraphElement(initial.indexOf("Roll 0")),
                  document.getParagraphElement(initial.indexOf("Roll 1")));

            log.add(SKILL_CHECKS, "<a href='person:42'>Doctor</a>" + REPORT_LINEBREAK + "Treatment");
            log.add(SKILL_CHECKS, "Last");
            panel.updateLog(log, SKILL_CHECKS);
            assertSame(document, panel.getTxtLog().getDocument());
            assertEquals(log.getHtml(SKILL_CHECKS), panel.getLogText());
            String result = text(document);
            assertTrue(result.startsWith(initial));
            assertTrue(result.indexOf("Treatment") > result.indexOf("Doctor"));
            assertTrue(result.indexOf("Last") > result.indexOf("Treatment"));
            assertSame(document.getParagraphElement(result.indexOf("Doctor")),
                  document.getParagraphElement(result.indexOf("Treatment")));
            assertNotSame(document.getParagraphElement(result.indexOf("Treatment")),
                  document.getParagraphElement(result.indexOf("Last")));
            assertEquals("person:42", document.getIterator(HTML.Tag.A).getAttributes().getAttribute(HTML.Attribute.HREF));
            assertEquals(document.getLength(), panel.getTxtLog().getCaretPosition());
        });
    }

    @Test
    void reportsHaveOneLeadingBreakAfterEachParagraphBoundaryIncludingOnAppend() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DailyReportLogPanel panel = new DailyReportLogPanel(mock(CampaignGUI.class));
            DailyReportLog log = new DailyReportLog();
            log.add(SKILL_CHECKS, "First" + REPORT_LINEBREAK + "Second");
            log.add(SKILL_CHECKS, "Third");
            panel.updateLog(log, SKILL_CHECKS);
            HTMLDocument document = (HTMLDocument) panel.getTxtLog().getDocument();
            String initial = text(document);
            int first = initial.indexOf("First");
            int second = initial.indexOf("Second");
            assertEquals(first, document.getParagraphElement(first).getStartOffset());
            assertSame(document.getParagraphElement(first), document.getParagraphElement(second));
            assertEquals(HTML.Tag.BR.toString(), document.getCharacterElement(second - 2).getName());
            assertEquals(HTML.Tag.BR.toString(), document.getCharacterElement(second - 1).getName());
            assertStartsAfterBlankLine(document, "Third");

            log.add(SKILL_CHECKS, "Fourth");
            panel.updateLog(log, SKILL_CHECKS);
            assertSame(document, panel.getTxtLog().getDocument());
            assertStartsAfterBlankLine(document, "Fourth");
        });
    }

    private static void assertStartsAfterBlankLine(HTMLDocument document, String entry) {
        int offset = text(document).indexOf(entry);
        assertTrue(offset > 0);
        assertEquals(offset - 1, document.getParagraphElement(offset).getStartOffset());
        assertEquals(HTML.Tag.BR.toString(), document.getCharacterElement(offset - 1).getName());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void failedRebuildDoesNotSkipEntriesOnTheNextAppend(boolean failAppendFirst) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DailyReportLogPanel panel = new DailyReportLogPanel(mock(CampaignGUI.class));
            DailyReportLog log = new DailyReportLog();
            log.add(SKILL_CHECKS, "First");
            panel.updateLog(log, SKILL_CHECKS);
            HTMLDocument original = (HTMLDocument) panel.getTxtLog().getDocument();
            HTMLEditorKit.Parser parser = original.getParser();
            log.add(SKILL_CHECKS, "Second");
            if (failAppendFirst) {
                original.setParser(new HTMLEditorKit.Parser() {
                    @Override
                    public void parse(Reader reader, HTMLEditorKit.ParserCallback callback, boolean ignoreCharSet)
                          throws IOException {
                        throw new IOException("Append failed");
                    }
                });
            } else {
                log.fetchAndClearNew(SKILL_CHECKS);
            }
            try (var ignored = mockConstruction(HTMLEditorKit.class, (kit, context) -> {
                when(kit.createDefaultDocument()).thenReturn(new HTMLDocument());
                doThrow(new IOException("Rebuild failed")).when(kit).read(any(Reader.class), any(), anyInt());
            })) {
                panel.updateLog(log, SKILL_CHECKS);
            } finally {
                original.setParser(parser);
            }
            assertSame(original, panel.getTxtLog().getDocument());
            assertEquals("First", panel.getLogText());
            log.add(SKILL_CHECKS, "Third");
            panel.updateLog(log, SKILL_CHECKS);
            String result = text((HTMLDocument) panel.getTxtLog().getDocument());
            assertEquals(List.of("First", "Second", "Third"), result.strip().lines().map(String::strip).toList());
            assertEquals(log.getHtml(SKILL_CHECKS), panel.getLogText());
        });
    }

    @Test
    void entriesArrivingWhileInstallingTheDocumentAreStillAppended() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DailyReportLogPanel panel = new DailyReportLogPanel(mock(CampaignGUI.class));
            DailyReportLog log = new DailyReportLog();
            log.add(SKILL_CHECKS, "Initial");
            panel.getTxtLog().addPropertyChangeListener("document", event -> log.add(SKILL_CHECKS, "During refresh"));
            panel.updateLog(log, SKILL_CHECKS);
            log.add(SKILL_CHECKS, "After refresh");
            panel.updateLog(log, SKILL_CHECKS);
            String result = text((HTMLDocument) panel.getTxtLog().getDocument());
            assertTrue(result.indexOf("During refresh") > result.indexOf("Initial"));
            assertTrue(result.indexOf("After refresh") > result.indexOf("During refresh"));
        });
    }

    @Test
    void rolloverReplacesYesterdayBeforeNotifyingAndOnlyNagsForRealContent() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CampaignGUI gui = mock(CampaignGUI.class);
            DailyReportLogPanel panel = new DailyReportLogPanel(gui);
            DailyReportLog log = new DailyReportLog();
            LocalDate today = LocalDate.of(3062, 10, 2);
            log.beginNewDay(dateHeader(today.minusDays(1)));
            panel.updateLog(log, AGGREGATE);
            verify(gui, never()).checkDailyLogNag(any());
            log.add(AGGREGATE, "Yesterday");
            panel.updateLog(log, AGGREGATE);
            HTMLDocument yesterday = (HTMLDocument) panel.getTxtLog().getDocument();

            log.clear();
            log.beginNewDay(dateHeader(today));
            log.add(AGGREGATE, "New entry");
            log.add(AGGREGATE, "Another entry");
            panel.updateLog(log, AGGREGATE);
            HTMLDocument current = (HTMLDocument) panel.getTxtLog().getDocument();
            assertFalse(text(yesterday).contains("New entry"));
            assertFalse(text(current).contains("Yesterday"));
            assertTrue(text(current).contains("New entry"));
            panel.updateLog(log, AGGREGATE);
            assertSame(current, panel.getTxtLog().getDocument());
            log.clear();
            log.beginNewDay(dateHeader(today.plusDays(1)));
            panel.updateLog(log, AGGREGATE);
            assertEquals(dateHeader(today.plusDays(1)), panel.getLogText());
            verify(gui, times(2)).checkDailyLogNag(AGGREGATE);
        });
    }

    @Test
    void multiDayPreviewKeepsOrderAndDaySeparatorsWithoutRaisingNotifications() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CampaignGUI gui = mock(CampaignGUI.class);
            DailyReportLogPanel panel = new DailyReportLogPanel(gui);
            panel.refreshDays(List.of(List.of("Monday", "First"), List.of("Tuesday", "Second")));
            HTMLDocument document = (HTMLDocument) panel.getTxtLog().getDocument();
            assertEquals("Monday" + REPORT_LINEBREAK + "First<hr>Tuesday" + REPORT_LINEBREAK + "Second",
                  panel.getLogText());
            String result = text(document);
            assertTrue(result.indexOf("Tuesday") > result.indexOf("First"));
            assertTrue(result.indexOf("Second") > result.indexOf("Tuesday"));
            assertNotSame(document.getParagraphElement(result.indexOf("Tuesday")),
                  document.getParagraphElement(result.indexOf("Second")));
            assertTrue(document.getIterator(HTML.Tag.HR).isValid());
            verify(gui, never()).checkDailyLogNag(any());
        });
    }

    @Test
    void queuedIdleReportCannotReplaceANewerBatchPreview() throws Exception {
        CampaignGUI gui = mock(CampaignGUI.class);
        Campaign campaign = mock(Campaign.class);
        DailyReportLog log = new DailyReportLog();
        when(gui.getCampaign()).thenReturn(campaign);
        when(campaign.getDailyReportLog()).thenReturn(log);
        // Run the dialog's event handler without constructing a top-level window in headless tests.
        AdvanceDaysDialog dialog = mock(AdvanceDaysDialog.class, CALLS_REAL_METHODS);
        when(dialog.getGUI()).thenReturn(gui);
        SwingUtilities.invokeAndWait(() -> {
            dialog.setSkillLogPanel(new DailyReportLogPanel(gui));
            DailyReportLogPanel empty = new DailyReportLogPanel(gui);
            dialog.setDailyLogPanel(empty);
            dialog.setBattleLogPanel(empty);
            dialog.setPoliticsLogPanel(empty);
            dialog.setPersonnelLogPanel(empty);
            dialog.setMedicalLogPanel(empty);
            dialog.setFinancesLogPanel(empty);
            dialog.setAcquisitionsLogPanel(empty);
            dialog.setTechnicalLogPanel(empty);
            dialog.setAggregateLogPanel(empty);

            // The queued refresh cannot run until this EDT task has installed the new preview.
            dialog.reportOverride(new ReportEvent(campaign, "Before"));
            dialog.setRunning(true);
            ReportEvent during = new ReportEvent(campaign, "During");
            dialog.reportOverride(during);
            assertTrue(during.isCancelled());
            log.add(SKILL_CHECKS, "Tuesday");
            dialog.setRunning(false);
            dialog.getSkillLogPanel().refreshDays(List.of(List.of("Monday"), List.of("Tuesday")));
        });
        SwingUtilities.invokeAndWait(() -> assertEquals("Monday<hr>Tuesday", dialog.getSkillLogPanel().getLogText()));

        log.add(SKILL_CHECKS, "New report");
        ReportEvent after = new ReportEvent(campaign, "New report");
        dialog.reportOverride(after);
        assertFalse(after.isCancelled());
        SwingUtilities.invokeAndWait(() -> assertEquals(log.getHtml(SKILL_CHECKS),
              dialog.getSkillLogPanel().getLogText()));
    }

    private static String dateHeader(LocalDate date) {
        return "<b>" + MekHQ.getMHQOptions().getLongDisplayFormattedDate(date) + "</b>";
    }

    private static String text(HTMLDocument document) {
        try {
            return document.getText(0, document.getLength());
        } catch (BadLocationException ex) {
            throw new AssertionError(ex);
        }
    }
}
