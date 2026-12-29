package com.hic.service;

import com.hic.exception.BadRequestException;
import com.hic.model.FaceData;
import com.hic.repository.FaceDataRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeFaceImageServiceTest {

    @Mock
    private FaceDataRepository faceDataRepository;

    @TempDir
    private Path tempDir;

    @Test
    void saveFaceImage_rejectsFilesLargerThanProfileLimitBeforePersistence() {
        EmployeeFaceImageService service = new EmployeeFaceImageService(faceDataRepository);
        ReflectionTestUtils.setField(service, "faceImagesDir", tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "face.jpg",
                "image/jpeg",
                new byte[(int) EmployeeFaceImageService.MAX_FACE_IMAGE_SIZE_BYTES + 1]);

        assertThatThrownBy(() -> service.saveFaceImage(7L, file))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(EmployeeFaceImageService.FACE_IMAGE_SIZE_ERROR);

        verifyNoInteractions(faceDataRepository);
        assertThat(tempDir).isEmptyDirectory();
    }

    @Test
    void getLatestEmployeeFacePublicUrl_returnsUrlOnlyWhenFileExists() throws Exception {
        EmployeeFaceImageService service = new EmployeeFaceImageService(faceDataRepository);
        ReflectionTestUtils.setField(service, "faceImagesDir", tempDir.toString());
        FaceData faceData = new FaceData();
        faceData.setEmployeeId(7L);
        faceData.setFaceImageUrl("employee-7.jpg");
        when(faceDataRepository.findTopByEmployeeIdOrderByCreatedAtDesc(7L))
                .thenReturn(Optional.of(faceData));

        assertThat(service.getLatestEmployeeFacePublicUrl(7L)).isEmpty();

        Files.write(tempDir.resolve("employee-7.jpg"), new byte[]{1, 2, 3});

        assertThat(service.getLatestEmployeeFacePublicUrl(7L))
                .contains("/api/faces/employee/7/image");
    }

    @Test
    void importRechecksPhotoAfterAcquiringTheEmployeeLock() throws Exception {
        var service = new EmployeeFaceImageService(faceDataRepository);
        ReflectionTestUtils.setField(service, "faceImagesDir", tempDir.toString());
        var existing = new FaceData();
        existing.setFaceImageUrl("existing.jpg");
        Files.write(tempDir.resolve("existing.jpg"), new byte[]{7});
        com.hic.util.TenantContext.setTenantId(1L);
        try {
            when(faceDataRepository.lockEmployee(7L, 1L)).thenReturn(Optional.of(7L));
            when(faceDataRepository.findTopByEmployeeIdOrderByCreatedAtDesc(7L)).thenReturn(Optional.of(existing));
            assertThat(service.saveImportedFaceIfAbsent(7L, new byte[]{8})).isFalse();
            var order = org.mockito.Mockito.inOrder(faceDataRepository);
            order.verify(faceDataRepository).lockEmployee(7L, 1L);
            order.verify(faceDataRepository).findTopByEmployeeIdOrderByCreatedAtDesc(7L);
            order.verifyNoMoreInteractions();
            assertThat(Files.readAllBytes(tempDir.resolve("existing.jpg"))).containsExactly(7);
        } finally {
            com.hic.util.TenantContext.clear();
        }
    }

    @Test
    void deleteFaceImages_removesStoredFilesAndMetadata() throws Exception {
        EmployeeFaceImageService service = new EmployeeFaceImageService(faceDataRepository);
        ReflectionTestUtils.setField(service, "faceImagesDir", tempDir.toString());
        FaceData faceData = new FaceData();
        faceData.setEmployeeId(7L);
        faceData.setFaceImageUrl("employee-7.jpg");
        Path imagePath = tempDir.resolve("employee-7.jpg");
        Files.write(imagePath, new byte[]{1, 2, 3});
        when(faceDataRepository.findByEmployeeId(7L)).thenReturn(List.of(faceData));

        service.deleteFaceImages(7L);

        assertThat(imagePath).doesNotExist();
        verify(faceDataRepository).deleteAll(List.of(faceData));
    }
}
