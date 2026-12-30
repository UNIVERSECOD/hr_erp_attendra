package com.abv.hrerpisapi.device.client;

import com.abv.hrerpisapi.dao.entity.DeviceEntity;
import com.abv.hrerpisapi.device.DigestHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;

import java.net.http.HttpResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IsapiClientFaceUploadTest {
    private IsapiClient testClient() {
        IsapiClient client = new IsapiClient();
        org.springframework.test.util.ReflectionTestUtils.setField(client, "targetPolicy",
                mock(com.abv.hrerpisapi.device.DeviceTargetPolicy.class));
        return client;
    }
    @Test
    void employeeSearchMatchesTheActualNumberAndHandlesFirmwareIgnoringTheFilter() throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setIp("device.invalid");
        String firstPage = "{\"UserInfoSearch\":{\"responseStatusStrg\":\"OK\",\"numOfMatches\":1,"
                + "\"totalMatches\":1,\"UserInfo\":[{\"employeeNo\":\"17\"}]}}";
        var mapper = new ObjectMapper();
        try (var clients = mockConstruction(DigestHttpClient.class, (client, context) ->
                when(client.post(anyString(), anyString(), anyString())).thenAnswer(call -> {
                    var search = mapper.readTree((String) call.getArgument(2)).path("UserInfoSearchCond");
                    if (search.has("EmployeeNoList")) {
                        assertThat(search.path("EmployeeNoList").get(0).path("employeeNo").asText()).isEqualTo("0017");
                    }
                    return reply(200, firstPage);
                }))) {
            assertThat(testClient().deviceUserExists(device, "0017")).isFalse();
            assertThat(clients.constructed()).hasSize(2);
            var requestBody = ArgumentCaptor.forClass(String.class);
            verify(clients.constructed().getFirst()).post(anyString(), eq("application/json"), requestBody.capture());
            assertThat(mapper.readTree(requestBody.getValue()).at("/UserInfoSearchCond/EmployeeNoList/0/employeeNo").asText())
                    .isEqualTo("0017");
        }
    }

    @Test
    void anUnavailableEmployeeSearchCannotAuthorizeCreatingThePerson() {
        DeviceEntity device = new DeviceEntity();
        device.setIp("device.invalid");
        try (var clients = mockConstruction(DigestHttpClient.class, (client, context) ->
                when(client.post(anyString(), anyString(), anyString())).thenAnswer(call -> reply(503, "")))) {
            assertThatThrownBy(() -> testClient().deviceUserExists(device, "0017"))
                    .isInstanceOf(IOException.class).hasMessageContaining("503");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"ResponseStatus\":{\"statusCode\":4,\"subStatusCode\":\"pictureQualityLow\",\"errorMsg\":\"private fixture\"}}",
        "<ResponseStatus><statusCode>4</statusCode><subStatusCode>pictureQualityLow</subStatusCode></ResponseStatus>"
    })
    void terminalRejectionInHttp200IsReportedWithoutTheRawBody(String body) throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setIp("device.invalid");
        try (var clients = mockConstruction(DigestHttpClient.class, (client, context) ->
                when(client.putBytes(anyString(), anyString(), any())).thenAnswer(call -> reply(200, body)))) {
            var result = testClient().uploadFaceToFDLib(device, "0017", new byte[]{1});
            assertThat(result.success()).isFalse();
            assertThat(result.responseSnippet()).contains("pictureQualityLow").doesNotContain("private fixture");
        }
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> reply(int httpStatus, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(httpStatus).when(response).statusCode();
        doReturn(body).when(response).body();
        return response;
    }

    @Test
    void multipartUploadRetainsOriginalPictureAndEmployeeIdentity() throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setIp("device.invalid");
        device.setUsername("test");
        device.setPassword("test");
        String employeeNo = "person-\"42\\test";
        byte[] photo = {(byte) 0xff, (byte) 0xd8, 0, 17, (byte) 0xff, (byte) 0xd9};
        @SuppressWarnings("unchecked")
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"statusCode\":1,\"statusString\":\"OK\"}");

        try (MockedConstruction<DigestHttpClient> clients = mockConstruction(DigestHttpClient.class,
                (client, context) -> when(client.putBytes(anyString(), anyString(), any(byte[].class)))
                        .thenReturn(response))) {
            IsapiClient client = testClient();
            assertThat(client.uploadFaceToFDLib(device, employeeNo, photo).success()).isTrue();
            ArgumentCaptor<String> contentType = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<byte[]> body = ArgumentCaptor.forClass(byte[].class);
            verify(clients.constructed().getFirst()).putBytes(
                    eq("/ISAPI/Intelligent/FDLib/FDSetUp?format=json"), contentType.capture(), body.capture());
            String multipart = new String(body.getValue(), StandardCharsets.ISO_8859_1);
            int jsonStart = multipart.indexOf("\r\n\r\n") + 4;
            int jsonEnd = multipart.indexOf("\r\n--", jsonStart);
            JsonNode metadata = new ObjectMapper().readTree(multipart.substring(jsonStart, jsonEnd));
            assertThat(metadata.path("saveFacePic").isBoolean()).isTrue();
            assertThat(metadata.path("saveFacePic").asBoolean()).isTrue();
            assertThat(metadata.path("FPID").asText()).isEqualTo(employeeNo);
            assertThat(metadata.path("FDID").asText()).isEqualTo("1");
            assertThat(metadata.path("faceLibType").asText()).isEqualTo("blackFD");
            int imageHeader = multipart.indexOf("name=\"FaceImage\"");
            int imageStart = multipart.indexOf("\r\n\r\n", imageHeader) + 4;
            assertThat(Arrays.copyOfRange(body.getValue(), imageStart, imageStart + photo.length)).isEqualTo(photo);
            String boundary = contentType.getValue().split("boundary=", 2)[1];
            assertThat(multipart).startsWith("--" + boundary + "\r\n").endsWith("\r\n--" + boundary + "--\r\n");
        }
    }
}
