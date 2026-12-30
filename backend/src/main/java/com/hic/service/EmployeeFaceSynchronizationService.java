package com.hic.service;

import com.hic.dto.DeviceEmployeeAssignmentDTO.EmployeeSyncResult;
import com.hic.exception.BadRequestException;
import com.hic.exception.ResourceNotFoundException;
import com.hic.repository.EmployeeRepository;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class EmployeeFaceSynchronizationService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeFaceImageService employeeFaceImageService;
    private final DeviceEmployeeAssignmentService deviceEmployeeAssignmentService;

    public EmployeeSyncResult saveAndSync(Long employeeId, MultipartFile file) {
        requireEmployeeInTenant(employeeId);
        employeeFaceImageService.saveFaceImage(employeeId, file);
        return deviceEmployeeAssignmentService.syncEmployee(employeeId);
    }

    public EmployeeSyncResult syncStoredPhoto(Long employeeId) {
        requireEmployeeInTenant(employeeId);
        if (!employeeFaceImageService.hasFaceImage(employeeId)) {
            throw new BadRequestException("Əməkdaşın profilində saxlanılmış şəkil tapılmadı.");
        }
        return deviceEmployeeAssignmentService.syncEmployee(employeeId);
    }

    private void requireEmployeeInTenant(Long employeeId) {
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null || employeeRepository.findById(employeeId)
                .filter(employee -> tenantId.equals(employee.getTenantId())).isEmpty()) {
            throw new ResourceNotFoundException("Employee", employeeId);
        }
    }
}
