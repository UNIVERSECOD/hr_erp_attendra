package com.abv.hrerpisapi.service;

import com.abv.hrerpisapi.controller.DeviceUserController.DeviceUserCreateRequest;
import com.abv.hrerpisapi.dao.entity.DeviceEntity;
import com.abv.hrerpisapi.dao.entity.DeviceUserEntity;
import com.abv.hrerpisapi.dao.repository.DeviceRepository;
import com.abv.hrerpisapi.dao.repository.DeviceUserRepository;
import com.abv.hrerpisapi.device.client.IsapiClient;
import com.abv.hrerpisapi.device.client.IsapiClient.UserOperationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceUserServiceTest {

    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private DeviceUserRepository deviceUserRepository;
    @Mock
    private IsapiClient isapiClient;
    @Mock
    private FaceImageNormalizer faceImageNormalizer;

    @InjectMocks
    private DeviceUserService service;

    @Test
    void firstSyncOfAnImportedEmployeeUpdatesTheExistingTerminalRecord() throws Exception {
        DeviceEntity terminal = device(101L);
        when(deviceRepository.findById(101L)).thenReturn(Optional.of(terminal));
        when(deviceUserRepository.save(any(DeviceUserEntity.class))).thenAnswer(call -> {
            DeviceUserEntity row = call.getArgument(0);
            row.setId(77L);
            return row;
        });
        when(isapiClient.deviceUserExists(terminal, "0017")).thenReturn(true);
        when(isapiClient.updateDeviceUser(terminal, "0017", "Test Person", "normal", null, null, null))
                .thenReturn(new UserOperationResult(true, 200, "ok"));

        var result = service.createDeviceUser(101L,
                new DeviceUserCreateRequest("0017", "Test Person", null, null, null, null));

        assertThat(result.id()).isEqualTo(77L);
        assertThat(result.syncedToDevice()).isTrue();
        verify(isapiClient, never()).addDeviceUser(any(), anyString(), any(), any(), any(), any(), any());
        verify(isapiClient, never()).deleteDeviceUser(any(), anyString());
    }

    @Test
    void sharedCachedEmployeeIsAddedOnlyToTheTargetTerminalWhenMissing() throws Exception {
        DeviceEntity terminal = device(102L);
        DeviceUserEntity cached = user(77L, "0017");
        cached.setUserType("visitor");
        cached.setSyncedToDevice(true);
        when(deviceRepository.findById(102L)).thenReturn(Optional.of(terminal));
        when(deviceUserRepository.findByEmployeeNo("0017")).thenReturn(Optional.of(cached));
        when(deviceUserRepository.save(cached)).thenReturn(cached);
        when(isapiClient.deviceUserExists(terminal, "0017")).thenReturn(false);
        when(isapiClient.addDeviceUser(terminal, "0017", "Test Person", "visitor", null, null, null))
                .thenReturn(new UserOperationResult(true, 200, "ok"));

        var result = service.createDeviceUser(102L,
                new DeviceUserCreateRequest("0017", "Test Person", null, null, null, null));
        assertThat(result.syncedToDevice()).isTrue();
        verify(isapiClient, never()).updateDeviceUser(any(), anyString(), any(), any(), any(), any(), any());
    }

    @Test
    void uploadFace_normalizesImageBeforeSendingToDevice() throws Exception {
        DeviceEntity device = device(1L);
        DeviceUserEntity cachedUser = user(7L, "1234");
        byte[] source = new byte[]{1, 2, 3};
        byte[] normalized = new byte[]{4, 5, 6};
        MockMultipartFile file = new MockMultipartFile("file", "face.png", "image/png", source);
        when(deviceRepository.findById(1L)).thenReturn(Optional.of(device));
        when(deviceUserRepository.findById(7L)).thenReturn(Optional.of(cachedUser));
        when(faceImageNormalizer.normalize(source))
                .thenReturn(new FaceImageNormalizer.NormalizedFaceImage(normalized, 720, 960));
        when(isapiClient.uploadFaceToFDLib(device, "1234", normalized))
                .thenReturn(new UserOperationResult(true, 200, "ok"));

        service.uploadFaceData(1L, 7L, file);

        verify(faceImageNormalizer).normalize(source);
        verify(isapiClient).uploadFaceToFDLib(device, "1234", normalized);
    }

    @Test
    void deleteByEmployeeNo_deletesUserAndLocalCache() throws Exception {
        DeviceEntity device = device(1L);
        DeviceUserEntity cachedUser = user(7L, "1234");
        when(deviceRepository.findById(1L)).thenReturn(Optional.of(device));
        when(isapiClient.deleteDeviceUser(device, "1234"))
                .thenReturn(new UserOperationResult(true, 200, "ok"));
        when(deviceUserRepository.findByEmployeeNo("1234")).thenReturn(Optional.of(cachedUser));

        service.deleteDeviceUserByEmployeeNo(1L, "1234");

        verify(isapiClient).deleteDeviceUser(device, "1234");
        verify(isapiClient, never()).deleteFaceFromFDLib(device, "1234");
        verify(deviceUserRepository).delete(cachedUser);
    }

    @Test
    void reconciliationOnlyDeletesTargetTerminalAndPreservesSharedCache() throws Exception {
        DeviceEntity device = device(900L);
        when(deviceRepository.findById(900L)).thenReturn(Optional.of(device));
        when(isapiClient.deleteDeviceUser(device, "1234")).thenReturn(new UserOperationResult(true, 200, "ok"));
        service.removeReconciledUser(900L, "1234");
        verify(isapiClient).deleteDeviceUser(device, "1234");
        org.mockito.Mockito.verifyNoInteractions(deviceUserRepository);
    }

    @Test
    void deleteByEmployeeNo_acceptsAlreadyMissingUser() throws Exception {
        DeviceEntity device = device(1L);
        when(deviceRepository.findById(1L)).thenReturn(Optional.of(device));
        when(isapiClient.deleteDeviceUser(device, "1234"))
                .thenReturn(new UserOperationResult(false, 404, "missing"));
        when(deviceUserRepository.findByEmployeeNo("1234")).thenReturn(Optional.empty());

        service.deleteDeviceUserByEmployeeNo(1L, "1234");

        verify(isapiClient).deleteDeviceUser(device, "1234");
        verify(isapiClient, never()).deleteFaceFromFDLib(device, "1234");
    }

    @Test
    void deleteByEmployeeNo_deviceFailureKeepsLocalCache() throws Exception {
        DeviceEntity device = device(1L);
        when(deviceRepository.findById(1L)).thenReturn(Optional.of(device));
        when(isapiClient.deleteDeviceUser(device, "1234"))
                .thenReturn(new UserOperationResult(false, 500, "device error"));

        assertThatThrownBy(() -> service.deleteDeviceUserByEmployeeNo(1L, "1234"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> {
                    ResponseStatusException exception = (ResponseStatusException) error;
                    org.assertj.core.api.Assertions.assertThat(exception.getStatusCode())
                            .isEqualTo(HttpStatus.BAD_GATEWAY);
                });

        verify(isapiClient).deleteDeviceUser(device, "1234");
        verify(isapiClient, never()).deleteFaceFromFDLib(device, "1234");
        verify(deviceUserRepository, never()).delete(org.mockito.ArgumentMatchers.any());
    }

    private DeviceEntity device(Long id) {
        DeviceEntity device = new DeviceEntity();
        device.setId(id);
        return device;
    }

    private DeviceUserEntity user(Long id, String employeeNo) {
        DeviceUserEntity user = new DeviceUserEntity();
        user.setId(id);
        user.setEmployeeNo(employeeNo);
        return user;
    }
}
