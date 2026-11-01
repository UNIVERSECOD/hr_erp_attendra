package com.hic.service;

import com.hic.dto.TabelMonthlyDTO;
import com.hic.model.LeaveType;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ArkozTabelExporterTest {
    @Test void allCalendarMonthLengthsKeepTotalsAfterLastDay() throws Exception {
        for (int days : List.of(28, 29, 30, 31)) {
            var data = new TabelMonthlyDTO(); data.setDaysInMonth(days); data.setYear(2026); data.setMonth(1); data.setRows(List.of());
            try (var book = WorkbookFactory.create(new ByteArrayInputStream(ArkozTabelExporter.export(data)))) {
                var sheet = book.getSheetAt(0);
                assertEquals("Tabel — 2026 / 1", sheet.getHeader().getCenter());
                assertEquals(days, sheet.getRow(1).getCell(days + 4).getNumericCellValue());
                assertEquals("Cəmi gün", sheet.getRow(0).getCell(days + 5).getStringCellValue());
                assertEquals("Cəmi saat", sheet.getRow(0).getCell(days + 6).getStringCellValue());
                assertEquals(8, sheet.getNumMergedRegions());
            }
        }
    }
    @Test void leaveCodesAreStableAndDoNotModifyStoredTypes() {
        assertEquals("m", ArkozTabelExporter.leaveCode(null));
        var type = new LeaveType(); type.setLeaveCode("SICK"); assertEquals("x", ArkozTabelExporter.leaveCode(type));
        type.setLeaveCode("BUSINESS_TRIP"); assertEquals("e", ArkozTabelExporter.leaveCode(type));
        type.setLeaveCode("ANNUAL"); assertEquals("m", ArkozTabelExporter.leaveCode(type));
        assertEquals("ANNUAL", type.getLeaveCode());
        assertEquals(List.of("m", "x", "ic", "i", "b", "e"), List.copyOf(ArkozTabelExporter.LEGEND.keySet()));
    }
}
