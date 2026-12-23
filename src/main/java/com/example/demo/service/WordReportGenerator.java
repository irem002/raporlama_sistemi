package com.example.demo.service;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import org.springframework.stereotype.Service;

import com.example.demo.entity.Report;
import com.example.demo.entity.WeeklyActivity;

@Service
public class WordReportGenerator {

    public String generateReportFile(Report report, List<WeeklyActivity> activities) {
        // Rapor dizinini oluştur
        String reportsDirPath = "reports";
        File reportsDir = new File(reportsDirPath);
        if (!reportsDir.exists()) {
            reportsDir.mkdirs();
        }

        String fileName = String.format("Report_W%d_%d_%d.docx", 
            report.getWeekNumber(), report.getReportYear(), report.getEngineer().getId());
        File file = new File(reportsDir, fileName);

        try (XWPFDocument document = new XWPFDocument();
             FileOutputStream out = new FileOutputStream(file)) {

            // 1. ANA BAŞLIK
            XWPFParagraph titlePara = document.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            titlePara.setSpacingAfter(200);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setText("HAFTALIK FAALİYET DURUM RAPORU");
            titleRun.setBold(true);
            titleRun.setFontSize(16);
            titleRun.setFontFamily("Segoe UI");
            titleRun.setColor("1A365D"); // Premium Lacivert

            // Name splitting
            String fullName = report.getEngineer().getFullName();
            String name = "";
            String surname = "";
            if (fullName != null) {
                fullName = fullName.trim();
                int lastSpaceIndex = fullName.lastIndexOf(' ');
                if (lastSpaceIndex != -1) {
                    name = fullName.substring(0, lastSpaceIndex).trim();
                    surname = fullName.substring(lastSpaceIndex).trim();
                } else {
                    name = fullName;
                }
            }

            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd.MM.yyyy");
            String startDateStr = report.getWeekStartDate().format(dtf);
            String endDateStr = report.getWeekEndDate().format(dtf);
            String dateRangeStr = String.format("%s–%s", startDateStr, endDateStr);

            // 2. ÜST BİLGİ ALANI (Sol Üst Köşe - Tablosuz/Hizalı Format)
            XWPFParagraph metaPara = document.createParagraph();
            metaPara.setAlignment(ParagraphAlignment.LEFT);
            metaPara.setSpacingAfter(300);
            
            XWPFRun r1 = metaPara.createRun();
            r1.setText("Adı : ");
            r1.setBold(true);
            r1.setFontSize(10);
            r1.setFontFamily("Segoe UI");
            
            XWPFRun r2 = metaPara.createRun();
            r2.setText(name);
            r2.setFontSize(10);
            r2.setFontFamily("Segoe UI");
            r2.addBreak();
            
            XWPFRun r3 = metaPara.createRun();
            r3.setText("Soyadı : ");
            r3.setBold(true);
            r3.setFontSize(10);
            r3.setFontFamily("Segoe UI");
            
            XWPFRun r4 = metaPara.createRun();
            r4.setText(surname);
            r4.setFontSize(10);
            r4.setFontFamily("Segoe UI");
            r4.addBreak();
            
            XWPFRun r5 = metaPara.createRun();
            r5.setText("Başlangıç - Bitiş : ");
            r5.setBold(true);
            r5.setFontSize(10);
            r5.setFontFamily("Segoe UI");
            
            XWPFRun r6 = metaPara.createRun();
            r6.setText(dateRangeStr);
            r6.setFontSize(10);
            r6.setFontFamily("Segoe UI");
            r6.addBreak();
            
            XWPFRun r7 = metaPara.createRun();
            r7.setText("Hafta : ");
            r7.setBold(true);
            r7.setFontSize(10);
            r7.setFontFamily("Segoe UI");
            
            XWPFRun r8 = metaPara.createRun();
            r8.setText(String.valueOf(report.getWeekNumber()));
            r8.setFontSize(10);
            r8.setFontFamily("Segoe UI");

            // 3. YAPILAN ÇALIŞMALAR BAŞLIĞI
            XWPFParagraph titleDonePara = document.createParagraph();
            titleDonePara.setAlignment(ParagraphAlignment.CENTER);
            titleDonePara.setSpacingBefore(200);
            titleDonePara.setSpacingAfter(150);
            XWPFRun doneTitleRun = titleDonePara.createRun();
            doneTitleRun.setText("YAPILAN ÇALIŞMALAR");
            doneTitleRun.setBold(true);
            doneTitleRun.setFontSize(12);
            doneTitleRun.setFontFamily("Segoe UI");
            doneTitleRun.setColor("1A365D");

            // Group all activities by Project Name
            java.util.Map<String, java.util.List<WeeklyActivity>> projectGroups = new java.util.LinkedHashMap<>();
            for (WeeklyActivity activity : activities) {
                String projName = activity.getProject().getProjectName();
                projectGroups.computeIfAbsent(projName, k -> new java.util.ArrayList<>()).add(activity);
            }
            
            for (java.util.Map.Entry<String, java.util.List<WeeklyActivity>> entry : projectGroups.entrySet()) {
                // Project Name Paragraph
                XWPFParagraph projPara = document.createParagraph();
                projPara.setSpacingBefore(100);
                projPara.setSpacingAfter(50);
                XWPFRun projRun = projPara.createRun();
                projRun.setText(entry.getKey() + ";");
                projRun.setBold(true);
                projRun.setFontSize(10);
                projRun.setFontFamily("Segoe UI");
                
                // Bullet points
                for (WeeklyActivity act : entry.getValue()) {
                    XWPFParagraph bulletPara = document.createParagraph();
                    bulletPara.setIndentationLeft(360); // Indent bullet
                    bulletPara.setSpacingAfter(30);
                    XWPFRun bulletRun = bulletPara.createRun();
                    bulletRun.setText("• " + act.getDescription());
                    bulletRun.setFontSize(10);
                    bulletRun.setFontFamily("Segoe UI");
                }
            }

            // Altına boşluk bırak
            XWPFParagraph space2 = document.createParagraph();
            space2.setSpacingAfter(400);

            // 5. İMZA ALANI
            XWPFTable signTable = document.createTable(1, 2);
            configureTableLayout(signTable, "9000");
            setTableGrid(signTable, new String[]{"4500", "4500"});
            
            XWPFTableRow signRow = signTable.getRow(0);
            applyRowCantSplit(signRow);
            
            // Mühendis
            XWPFTableCell engSign = signRow.getCell(0);
            setCellWidth(engSign, "4500");
            XWPFParagraph engp = engSign.getParagraphs().get(0);
            engp.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun engr = engp.createRun();
            engr.setText("Hazırlayan (Mühendis)\n\n\n\n" + report.getEngineer().getFullName() + "\nİmza / Tarih");
            engr.setFontSize(10);
            engr.setFontFamily("Segoe UI");

            // Şef
            XWPFTableCell chiefSign = signRow.getCell(1);
            setCellWidth(chiefSign, "4500");
            XWPFParagraph chiefp = chiefSign.getParagraphs().get(0);
            chiefp.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun chiefr = chiefp.createRun();
            String chiefName = report.getEngineer().getManager() != null ? report.getEngineer().getManager().getFullName() : "Şef Bulunamadı";
            chiefr.setText("Onaylayan (Şef)\n\n\n\n" + chiefName + "\nİmza / Tarih");
            chiefr.setFontSize(10);
            chiefr.setFontFamily("Segoe UI");

            document.write(out);
            return file.getAbsolutePath();

        } catch (IOException e) {
            throw new RuntimeException("Word raporu oluşturulurken hata oluştu!", e);
        }
    }

    private void setCellWidth(XWPFTableCell cell, String widthStr) {
        cell.setWidth(widthStr);
        if (cell.getCTTc() != null) {
            if (cell.getCTTc().getTcPr() == null) {
                cell.getCTTc().addNewTcPr();
            }
            if (cell.getCTTc().getTcPr().getTcW() == null) {
                cell.getCTTc().getTcPr().addNewTcW();
            }
            cell.getCTTc().getTcPr().getTcW().setType(STTblWidth.DXA);
            cell.getCTTc().getTcPr().getTcW().setW(new BigInteger(widthStr));
        }
    }

    private void configureTableLayout(XWPFTable table, String totalWidthDxa) {
        table.setWidth("100%");
        if (table.getCTTbl() != null) {
            if (table.getCTTbl().getTblPr() == null) {
                table.getCTTbl().addNewTblPr();
            }
            CTTblPr tblPr = table.getCTTbl().getTblPr();
            if (tblPr.getTblW() == null) {
                tblPr.addNewTblW();
            }
            tblPr.getTblW().setType(STTblWidth.DXA);
            tblPr.getTblW().setW(new BigInteger(totalWidthDxa));
            
            if (tblPr.getTblLayout() == null) {
                tblPr.addNewTblLayout();
            }
            tblPr.getTblLayout().setType(STTblLayoutType.AUTOFIT);
        }
    }

    private void applyRowCantSplit(XWPFTableRow row) {
        if (row.getCtRow() != null) {
            if (row.getCtRow().getTrPr() == null) {
                row.getCtRow().addNewTrPr();
            }
            row.getCtRow().getTrPr().addNewCantSplit();
        }
    }

    private void setTableGrid(XWPFTable table, String[] colWidths) {
        if (table.getCTTbl() != null) {
            CTTblGrid tblGrid = table.getCTTbl().getTblGrid();
            if (tblGrid == null) {
                tblGrid = table.getCTTbl().addNewTblGrid();
            } else {
                if (tblGrid.getGridColList() != null) {
                    tblGrid.getGridColList().clear();
                }
            }
            
            for (String width : colWidths) {
                CTTblGridCol gridCol = tblGrid.addNewGridCol();
                gridCol.setW(new BigInteger(width));
            }
        }
    }
}
