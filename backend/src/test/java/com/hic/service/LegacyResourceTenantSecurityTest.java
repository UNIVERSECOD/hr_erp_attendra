package com.hic.service;

import com.hic.dto.AttendanceDTO;
import com.hic.dto.PositionDTO;
import com.hic.exception.ResourceNotFoundException;
import com.hic.model.*;
import com.hic.repository.*;
import com.hic.util.TenantContext;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.stream.IntStream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LegacyResourceTenantSecurityTest {
    @Mock TimetableRepository timetables;
    @Mock WorkScheduleRepository schedules;
    @Mock EmployeeRepository employees;
    @Mock PositionRepository positions;
    @Mock DepartmentRepository departments;
    @Mock AttendanceLogRepository logs;
    @Mock DailyAttendanceSummaryRepository summaries;
    @InjectMocks TimetableService timetableService;
    @InjectMocks WorkScheduleService scheduleService;
    @InjectMocks PositionService positionService;
    @InjectMocks AttendanceService attendanceService;

    @BeforeEach void tenant() { TenantContext.setTenantId(1L); }
    @AfterEach void clear() { TenantContext.clear(); }

    @Test void foreignTimetableCannotBeReadUpdatedOrDeleted() {
        Timetable foreign = new Timetable(); foreign.setTenantId(2L);
        when(timetables.findById(9L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> timetableService.getById(9L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> timetableService.update(9L, new Timetable())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> timetableService.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
        verify(timetables, never()).save(any());
        verify(timetables, never()).deleteById(any());
    }

    @Test void timetableCreationCannotOverwriteSubmittedIdsOrTenant() {
        Timetable input = new Timetable();
        input.setId(90L); input.setTenantId(2L); input.setName("Fixture"); input.setShiftType("STANDARD");
        input.setDayRules(new java.util.ArrayList<>(IntStream.rangeClosed(1, 7).mapToObj(day -> {
            TimetableDayRule rule = new TimetableDayRule();
            rule.setId((long) day); rule.setDayOfWeek(day);
            rule.setStartTime(LocalTime.of(9, 0)); rule.setEndTime(LocalTime.of(18, 0));
            return rule;
        }).toList()));
        when(timetables.save(any())).thenAnswer(call -> call.getArgument(0));
        Timetable saved = timetableService.create(input);
        assertThat(saved.getId()).isNull();
        assertThat(saved.getTenantId()).isEqualTo(1L);
        assertThat(saved.getDayRules()).allSatisfy(rule -> assertThat(rule.getId()).isNull());
    }

    @Test void foreignEmployeeSchedulesCannotBeReadChangedOrDeleted() {
        WorkSchedule foreign = new WorkSchedule(); foreign.setId(9L); foreign.setEmployeeId(22L);
        when(schedules.findById(9L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> scheduleService.getByEmployee(22L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> scheduleService.getById(9L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> scheduleService.create(foreign)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> scheduleService.update(9L, foreign)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> scheduleService.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
        verify(schedules, never()).save(any());
        verify(schedules, never()).deleteById(any());
        verify(schedules, never()).findByEmployeeId(any());
    }

    @Test void scheduleUpdateCannotMoveAnOwnedScheduleToForeignEmployee() {
        WorkSchedule owned = new WorkSchedule(); owned.setId(9L); owned.setEmployeeId(11L);
        when(schedules.findById(9L)).thenReturn(Optional.of(owned));
        when(employees.findByTenantIdAndId(1L, 11L)).thenReturn(Optional.of(new Employee()));
        WorkSchedule changed = new WorkSchedule(); changed.setEmployeeId(22L);
        assertThatThrownBy(() -> scheduleService.update(9L, changed)).isInstanceOf(ResourceNotFoundException.class);
        verify(schedules, never()).save(any());
    }

    @Test void scheduleCreationDoesNotUseClientSuppliedExistingId() {
        when(employees.findByTenantIdAndId(1L, 11L)).thenReturn(Optional.of(new Employee()));
        when(schedules.save(any())).thenAnswer(call -> call.getArgument(0));
        WorkSchedule input = new WorkSchedule(); input.setId(99L); input.setEmployeeId(11L);
        assertThat(scheduleService.create(input).getId()).isNull();
    }

    @Test void foreignPositionCannotBeReadChangedOrDeleted() {
        Position foreign = new Position(); foreign.setTenantId(2L);
        when(positions.findById(9L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> positionService.getById(9L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> positionService.update(9L, new PositionDTO())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> positionService.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
        verify(positions, never()).save(any());
        verify(positions, never()).deleteById(any());
    }

    @Test void positionCannotBeCreatedInForeignDepartment() {
        Department foreign = new Department(); foreign.setTenantId(2L);
        when(departments.findById(22L)).thenReturn(Optional.of(foreign));
        PositionDTO input = new PositionDTO(); input.setDepartmentId(22L);
        assertThatThrownBy(() -> positionService.create(input)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(positions);
    }

    @Test void foreignEmployeeCannotReceiveAttendanceOrSummaryWrites() {
        AttendanceDTO input = new AttendanceDTO(); input.setEmployeeId(22L);
        assertThatThrownBy(() -> attendanceService.logAttendance(input)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> attendanceService.generateDailySummary(22L, LocalDate.of(2026, 11, 9)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(logs, summaries);
    }

    @Test void ownedEmployeeAttendancePreservesTheExistingWriteFlow() {
        Employee owned = new Employee(); owned.setId(11L); owned.setTenantId(1L);
        when(employees.findByTenantIdAndId(1L, 11L)).thenReturn(Optional.of(owned));
        when(logs.save(any())).thenAnswer(call -> call.getArgument(0));
        AttendanceDTO input = new AttendanceDTO(); input.setEmployeeId(11L);
        assertThat(attendanceService.logAttendance(input).getEmployeeId()).isEqualTo(11L);
        verify(logs).save(any());
    }
}
