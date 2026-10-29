package com.hic.service;

import com.hic.dto.TabelMonthlyDTO;
import com.hic.model.LeaveType;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Arkoz's two-row payroll layout; values remain numeric decimal hours. */
final class ArkozTabelExporter {
    static final Map<String, String> LEGEND;
    static {
        var codes = new LinkedHashMap<String, String>();
        codes.put("m", "Məzuniyyət"); codes.put("x", "Xəstəlik");
        codes.put("ic", "İcazə"); codes.put("i", "İstirahət");
        codes.put("b", "Bayram"); codes.put("e", "Ezamiyyət");
        LEGEND = Collections.unmodifiableMap(codes);
    }

    static String leaveCode(LeaveType type) {
        if (type == null) return "m";
        String code = type.getLeaveCode() == null ? "" : type.getLeaveCode().toUpperCase(Locale.ROOT);
        String abbreviation = type.getShortName() == null ? "" : type.getShortName().toLowerCase(Locale.ROOT);
        if (code.equals("SICK") || abbreviation.equals("x")) return "x";
        if (code.equals("BUSINESS_TRIP") || code.equals("BUSINESS") || abbreviation.equals("e")) return "e";
        return "m";
    }

    static byte[] export(TabelMonthlyDTO data) {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("00");
            int days = data.getDaysInMonth(), last = days + 6;
            var font = book.createFont(); font.setFontName("Times New Roman"); font.setFontHeightInPoints((short) 12);
            var body = book.createCellStyle(); body.setFont(font);
            body.setVerticalAlignment(VerticalAlignment.CENTER);
            body.setAlignment(HorizontalAlignment.CENTER); body.setWrapText(true);
            body.setBorderTop(BorderStyle.THIN); body.setBorderBottom(BorderStyle.THIN);
            body.setBorderLeft(BorderStyle.THIN); body.setBorderRight(BorderStyle.THIN);
            var text = book.createCellStyle(); text.cloneStyleFrom(body); text.setAlignment(HorizontalAlignment.LEFT);
            var bold = book.createFont(); bold.setFontName("Times New Roman"); bold.setFontHeightInPoints((short) 12); bold.setBold(true);
            var header = book.createCellStyle(); header.cloneStyleFrom(body); header.setFont(bold);
            var red = book.createFont(); red.setFontName("Times New Roman"); red.setFontHeightInPoints((short) 12); red.setColor(IndexedColors.RED.getIndex());
            var terminated = book.createCellStyle(); terminated.cloneStyleFrom(text); terminated.setFont(red);
            for (int row = 0; row < 2; row++) {
                var h = sheet.createRow(row); h.setHeightInPoints(row == 0 ? 20.25f : 23.25f);
                for (int col = 0; col <= last; col++) h.createCell(col).setCellStyle(header);
            }
            String[] titles = {"S/S", "İşçi nömrəsi", "Soyadı, Adı, Atasının adı", "Struktur bölməsi", "Vəzifəsi"};
            for (int col = 0; col < titles.length; col++) {
                sheet.getRow(0).getCell(col).setCellValue(titles[col]);
                sheet.addMergedRegion(new CellRangeAddress(0, 1, col, col));
            }
            sheet.getRow(0).getCell(5).setCellValue("Ayın günləri");
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 5, 4 + days));
            for (int day = 1; day <= days; day++) sheet.getRow(1).getCell(day + 4).setCellValue(day);
            sheet.getRow(0).getCell(days + 5).setCellValue("Cəmi gün");
            sheet.getRow(0).getCell(last).setCellValue("Cəmi saat");
            for (int col = days + 5; col <= last; col++) sheet.addMergedRegion(new CellRangeAddress(0, 1, col, col));
            int rowIndex = 2;
            for (var employee : data.getRows()) {
                var row = sheet.createRow(rowIndex++); row.setHeightInPoints(30);
                for (int col = 0; col <= last; col++) row.createCell(col).setCellStyle(col >= 1 && col <= 4 ? text : body);
                row.getCell(0).setCellValue(rowIndex - 2);
                row.getCell(1).setCellValue(employee.getEmployeeId() == null ? "" : employee.getEmployeeId());
                row.getCell(2).setCellValue(employee.getFullName());
                if (employee.getEmploymentStatus() == com.hic.model.Employee.EmploymentStatus.TERMINATED) row.getCell(2).setCellStyle(terminated);
                row.getCell(3).setCellValue(employee.getDepartment()); row.getCell(4).setCellValue(employee.getPosition());
                for (int day = 1; day <= days; day++) {
                    Object value = employee.getDaily().get(day);
                    var cell = row.getCell(day + 4);
                    if (value instanceof Number hours) cell.setCellValue(hours.doubleValue());
                    else if (value != null) cell.setCellValue(value.toString());
                }
                row.getCell(days + 5).setCellValue(employee.getWorkingDays());
                row.getCell(last).setCellValue(employee.getTotalHours());
            }
            rowIndex++;
            var legendStyle = book.createCellStyle(); legendStyle.setFont(font);
            for (var entry : LEGEND.entrySet()) {
                var row = sheet.createRow(rowIndex++);
                row.createCell(1).setCellValue(entry.getKey()); row.createCell(2).setCellValue(entry.getValue());
                row.getCell(1).setCellStyle(legendStyle); row.getCell(2).setCellStyle(legendStyle);
            }
            sheet.setColumnWidth(0, (int) (5.11 * 256)); sheet.setColumnWidth(1, 13 * 256);
            sheet.setColumnWidth(2, (int) (35.33 * 256)); sheet.setColumnWidth(3, (int) (35.44 * 256)); sheet.setColumnWidth(4, (int) (35.44 * 256));
            for (int col = 5; col <= days + 4; col++) sheet.setColumnWidth(col, 4 * 256);
            sheet.setColumnWidth(days + 5, (int) (8.33 * 256)); sheet.setColumnWidth(last, (int) (7.55 * 256));
            sheet.createFreezePane(5, 2);
            sheet.setFitToPage(true); sheet.getPrintSetup().setLandscape(true);
            sheet.getPrintSetup().setPaperSize(PrintSetup.A3_PAPERSIZE);
            sheet.getPrintSetup().setFitWidth((short) 1); sheet.getPrintSetup().setFitHeight((short) 0);
            sheet.setRepeatingRows(new CellRangeAddress(0, 1, -1, -1));
            book.setPrintArea(0, 0, last, 0, rowIndex - 1);
            sheet.getHeader().setCenter("Arkoz — " + data.getYear() + " / " + data.getMonth());
            sheet.getFooter().setRight("&P / &N");
            book.write(out); return out.toByteArray();
        } catch (Exception ex) { throw new IllegalStateException("Arkoz tabel Excel faylı hazırlanmadı", ex); }
    }
}
