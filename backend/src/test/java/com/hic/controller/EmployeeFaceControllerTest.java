package com.hic.controller;

import com.hic.dto.DeviceEmployeeAssignmentDTO.EmployeeSyncResult;
import com.hic.service.EmployeeFaceImageService;
import com.hic.service.EmployeeFaceSynchronizationService;
import com.hic.repository.EmployeeRepository;
import com.hic.model.Employee;
import com.hic.util.TenantContext;
import com.hic.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.util.ArrayList;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeFaceControllerTest {

    @Mock
    private EmployeeFaceImageService employeeFaceImageService;

    @Mock
    private EmployeeFaceSynchronizationService employeeFaceSynchronizationService;

    @Mock
    private EmployeeRepository employeeRepository;

    @BeforeEach void tenant() { TenantContext.setTenantId(1L); }
    @AfterEach void clearTenant() { TenantContext.clear(); }

    private void employeeInTenant(Long tenantId) {
        Employee employee = new Employee();
        employee.setTenantId(tenantId);
        when(employeeRepository.findById(55L)).thenReturn(Optional.of(employee));
    }

    @InjectMocks
    private EmployeeFaceController controller;

    @Test
    void uploadEmployeeFaceImage_returnsDeviceSynchronizationResult() {
        employeeInTenant(1L);
        MockMultipartFile file = new MockMultipartFile("file", "face.jpg", "image/jpeg", new byte[]{1, 2, 3});
        EmployeeSyncResult syncResult = new EmployeeSyncResult(55L, 2, 2, 2, 0, 0, new ArrayList<>());
        when(employeeFaceSynchronizationService.saveAndSync(55L, file)).thenReturn(syncResult);

        var response = controller.uploadEmployeeFaceImage(55L, file);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isSameAs(syncResult);
        verify(employeeFaceSynchronizationService).saveAndSync(55L, file);
    }

    @Test
    void deleteEmployeeFaceImage_removesImageAndReturnsNoContent() {
        employeeInTenant(1L);
        var response = controller.deleteEmployeeFaceImage(55L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(employeeFaceImageService).deleteFaceImages(55L);
    }

    @Test void foreignTenantCannotReadDeleteOrReplaceThePhoto() {
        employeeInTenant(2L);
        assertThatThrownBy(() -> controller.getEmployeeFaceImage(55L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> controller.deleteEmployeeFaceImage(55L)).isInstanceOf(ResourceNotFoundException.class);
        var file = new MockMultipartFile("file", "face.jpg", "image/jpeg", new byte[]{1});
        assertThatThrownBy(() -> controller.uploadEmployeeFaceImage(55L, file)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(employeeFaceImageService, employeeFaceSynchronizationService);
    }

    @Test void missingTenantCannotReadOrDeletePhotos() {
        TenantContext.clear();
        assertThatThrownBy(() -> controller.getEmployeeFaceImage(55L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> controller.deleteEmployeeFaceImage(55L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(employeeRepository, employeeFaceImageService, employeeFaceSynchronizationService);
    }
}
