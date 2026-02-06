package com.scheduler.server.controller;

import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.server.service.TaskAcquireService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TaskAcquireLongPollingTimeoutE2ETest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @MockBean
    private TaskAcquireService taskAcquireService;

    @Test
    void acquire_shouldAutoTimeout_andReturnEmptyList() throws Exception {
        when(taskAcquireService.acquireTasks(anyString(), anyString(), anyInt()))
            .thenReturn(Collections.emptyList());

        long waitTimeMs = 300;

        TaskAcquireRequest request = new TaskAcquireRequest();
        request.setTaskType("FileProcessor");
        request.setExecutorId("worker-1");
        request.setBatchSize(1);
        request.setWaitTimeMs(waitTimeMs);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<TaskAcquireRequest> httpEntity = new HttpEntity<>(request, headers);

        String url = "http://localhost:" + port + "/api/v1/tasks/acquire";

        long startNs = System.nanoTime();
        ResponseEntity<ApiResponse<List<TaskVO>>> response = restTemplate.exchange(
            url,
            HttpMethod.POST,
            httpEntity,
            new ParameterizedTypeReference<>() {}
        );
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isTrue();
        assertThat(response.getBody().getData()).isNotNull();
        assertThat(response.getBody().getData()).isEmpty();
        assertThat(elapsedMs).isGreaterThanOrEqualTo(waitTimeMs - 80);
        assertThat(elapsedMs).isLessThan(5_000);
    }
}
