package com.hic.service;

import com.hic.exception.ResourceNotFoundException;
import com.hic.model.WorkSchedule;
import com.hic.repository.EmployeeRepository;
import com.hic.repository.WorkScheduleRepository;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WorkScheduleService {

    private final WorkScheduleRepository workScheduleRepository;
    private final EmployeeRepository employeeRepository;

    public List<WorkSchedule> getByEmployee(Long employeeId) {
        requireEmployee(employeeId);
        return workScheduleRepository.findByEmployeeId(employeeId);
    }

    public WorkSchedule getById(Long id) {
        WorkSchedule schedule = workScheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("WorkSchedule", id));
        requireEmployee(schedule.getEmployeeId());
        return schedule;
    }

    @Transactional
    public WorkSchedule create(WorkSchedule schedule) {
        requireEmployee(schedule.getEmployeeId());
        schedule.setId(null);
        return workScheduleRepository.save(schedule);
    }

    @Transactional
    public WorkSchedule update(Long id, WorkSchedule updated) {
        WorkSchedule existing = getById(id);
        requireEmployee(updated.getEmployeeId());
        updated.setId(existing.getId());
        return workScheduleRepository.save(updated);
    }

    @Transactional
    public void delete(Long id) {
        getById(id);
        workScheduleRepository.deleteById(id);
    }

    private void requireEmployee(Long employeeId) {
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null || employeeId == null || employeeRepository.findByTenantIdAndId(tenantId, employeeId).isEmpty()) {
            throw new ResourceNotFoundException("Employee", employeeId);
        }
    }
}
