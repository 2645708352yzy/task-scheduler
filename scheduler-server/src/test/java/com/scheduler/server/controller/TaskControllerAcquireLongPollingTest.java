package com.scheduler.server.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.server.service.TaskAcquireLongPollingManager;
import com.scheduler.server.service.TaskAppService;
import com.scheduler.server.service.TaskVoAssembler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.async.DeferredResult;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TaskController.class)
class TaskControllerAcquireLongPollingTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private TaskAppService taskAppService;

    @MockBean
    private TaskAcquireLongPollingManager taskAcquireLongPollingManager;

    @MockBean
    private TaskVoAssembler taskVoAssembler;

    @Test
    void acquire_shouldUseAsyncDeferredResult() throws Exception {
        DeferredResult<ApiResponse<List<TaskVO>>> deferredResult = new DeferredResult<>(20_000L);

        when(taskAcquireLongPollingManager.acquire(any())).thenReturn(deferredResult);

        String body = """
            {
              "taskType": "FileProcessor",
              "executorId": "worker-1",
              "batchSize": 10,
              "waitTimeMs": 20000
            }
            """;

        var mvcResult = mockMvc.perform(post("/api/v1/tasks/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(request().asyncStarted())
            .andReturn();

        TaskVO vo = new TaskVO();
        vo.setTaskId("t1");
        vo.setTaskType("FileProcessor");
        deferredResult.setResult(ApiResponse.success(List.of(vo)));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data[0].taskId").value("t1"));
    }
}

