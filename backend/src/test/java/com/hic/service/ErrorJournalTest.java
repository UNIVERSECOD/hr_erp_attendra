package com.hic.service;

import com.hic.exception.BadRequestException;
import com.hic.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErrorJournalTest {
    final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    final ErrorJournal journal = new ErrorJournal(jdbc, tx);

    @BeforeEach void setup() {
        TenantContext.setTenantId(8L);
        TenantContext.setUserId(42L);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }
    @AfterEach void clear() { TenantContext.clear(); }

    @Test void storesDiagnosticCodeAndTenantWithoutRawErrorOrBiometrics() {
        journal.failure(ErrorJournal.Source.DEVICE, "Üz şəklinin göndərilməsi", "Terminal üz şəklini qəbul etmədi.",
                71L, 12L, new IllegalStateException("Terminal üz şəklini qəbul etmədi (HTTP 200, pictureQualityLow).",
                        new RuntimeException("private-fixture")));
        var args = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(contains("INSERT INTO application_errors"), args.capture());
        assertThat(args.getValue().getValue("code")).isEqualTo("pictureQualityLow");
        assertThat(args.getValue().getValue("tenant")).isEqualTo(8L);
        assertThat(args.getValue().getValue("device")).isEqualTo(71L);
        assertThat(args.getValue().getValue("actor")).isEqualTo(42L);
        assertThat(args.getValue().toString()).doesNotContain("private-fixture");
    }
    @Test void uncataloguedExceptionTextIsNotStored() {
        journal.failure(ErrorJournal.Source.DEVICE, "Qeydiyyat", "Terminal cavab vermədi.", null, null,
                new IllegalStateException("private-fixture"));
        var args = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(anyString(), args.capture());
        assertThat(args.getValue().getValue("message")).isEqualTo("Terminal cavab vermədi.");
        assertThat(args.getValue().toString()).doesNotContain("private-fixture");
    }
    @Test void missingTenantCannotReadOrWrite() {
        TenantContext.clear();
        journal.record(ErrorJournal.Source.API, "GET", "Test", 500, null, null, null, null);
        assertThatThrownBy(() -> journal.list(null, null, null, null, 0, 25)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(jdbc);
    }
    @Test void invalidInputRecordsTheFieldNameWithoutItsValue() {
        var rejected = new org.springframework.validation.BeanPropertyBindingResult(new Object(), "request");
        rejected.addError(new org.springframework.validation.FieldError("request", "personalCode", "private-fixture",
                false, null, null, null));
        var invalid = mock(org.springframework.web.bind.MethodArgumentNotValidException.class);
        when(invalid.getBindingResult()).thenReturn(rejected);
        when(invalid.getStackTrace()).thenReturn(new StackTraceElement[0]);
        journal.httpFailure(ErrorJournal.Source.API, "PUT /api/employees/{id}", "Sorğu qəbul edilmədi.", 400, invalid);
        var args = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(anyString(), args.capture());
        assertThat(args.getValue().getValue("message")).isEqualTo("Yoxlamadan keçməyən sahələr: personalCode.");
        assertThat(args.getValue().toString()).doesNotContain("private-fixture");
    }
    @Test void anUnavailableJournalDoesNotChangeTheBusinessOperation() {
        when(jdbc.update(anyString(), any(SqlParameterSource.class))).thenThrow(new DataAccessResourceFailureException("offline"));
        assertThatCode(() -> journal.record(ErrorJournal.Source.API, "GET", "Test", 500, null, null, null, null)).doesNotThrowAnyException();
        verify(tx).rollback(any());
    }
}
