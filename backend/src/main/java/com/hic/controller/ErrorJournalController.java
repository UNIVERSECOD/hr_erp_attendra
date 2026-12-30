package com.hic.controller;

import com.hic.dto.ApiResponse;
import com.hic.service.ErrorJournal;
import com.hic.util.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/error-log")
@RequiredArgsConstructor
public class ErrorJournalController {
    private final ErrorJournal journal;

    @GetMapping
    @PreAuthorize("hasRole('HEAD_OFFICE_HR')")
    public ResponseEntity<ApiResponse<Page<ErrorJournal.Entry>>> list(
            @RequestParam(required = false) ErrorJournal.Source source,
            @RequestParam(required = false) LocalDate start, @RequestParam(required = false) LocalDate end,
            @RequestParam(required = false) Long id, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(journal.list(source, start, end, id, page, size)));
    }

    public enum Screen { EMPLOYEES, DEVICES, SETTINGS, ATTENDANCE, REPORTS, DASHBOARD, AREAS, DEPARTMENTS,
        POSITIONS, SESSIONS, TRANSPORT, SCHEDULE, TIMESHEET, LEAVE, ACCESS, DEVICE_SEARCH, IMPORT, AUDIT, JOURNAL, OTHER }
    public enum BrowserError { SCRIPT, PROMISE }
    public enum ExceptionType { Error, TypeError, ReferenceError, RangeError, SyntaxError, URIError, AggregateError, AxiosError }
    public record BrowserReport(@NotNull Screen screen, @NotNull BrowserError kind, ExceptionType type,
                                @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,64}-[A-Za-z0-9_-]{8}\\.js") String asset,
                                @Min(1) @Max(10000000) Integer line, @Min(1) @Max(10000000) Integer column) {}

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Void> invalidReport() {
        return ResponseEntity.badRequest().build();
    }

    @PostMapping("/browser")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> reportBrowser(@Valid @RequestBody BrowserReport report) {
        if (TenantContext.getTenantId() == null) {
            return ResponseEntity.badRequest().build();
        }
        String location = report.asset();
        if (location != null && report.line() != null) {
            location += ":" + report.line() + (report.column() == null ? "" : ":" + report.column());
        }
        journal.browserFailure(report.screen().name(),
                report.kind() == BrowserError.SCRIPT ? "Səhifədə proqram xətası yarandı." : "Brauzerdə əməliyyat tamamlana bilmədi.",
                report.type() == null ? report.kind().name() : report.type().name(), location);
        return ResponseEntity.noContent().build();
    }
}
