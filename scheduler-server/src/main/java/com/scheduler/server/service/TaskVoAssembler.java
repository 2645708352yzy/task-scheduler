package com.scheduler.server.service;

import com.scheduler.common.constant.TaskStatus;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.core.domain.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class TaskVoAssembler {

    public TaskVO toVO(Task task) {
        TaskVO vo = new TaskVO();
        vo.setTaskId(task.getTaskId());
        vo.setUserId(task.getUserId());
        vo.setTaskType(task.getTaskType());
        vo.setStatus(task.getStatus());
        vo.setStatusDesc(TaskStatus.fromCode(task.getStatus()).getDescription());
        vo.setPriority(task.getPriority());
        vo.setCurrentStage(task.getCurrentStage());
        vo.setRetryCount(task.getCurrentRetry());
        vo.setCreateTime(task.getCreatedAt());
        vo.setUpdateTime(task.getUpdatedAt());
        return vo;
    }

    public List<TaskVO> toVOList(List<Task> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return List.of();
        }
        return tasks.stream().map(this::toVO).collect(Collectors.toList());
    }
}

