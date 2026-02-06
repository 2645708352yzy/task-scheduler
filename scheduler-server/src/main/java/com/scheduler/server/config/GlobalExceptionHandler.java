package com.scheduler.server.config;

import com.scheduler.common.constant.ErrorCode;
import com.scheduler.common.exception.*;
import com.scheduler.common.model.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全局异常处理器
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    
    /**
     * 处理任务不存在异常
     */
    @ExceptionHandler(TaskNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> handleTaskNotFoundException(TaskNotFoundException e) {
        log.warn("任务不存在: {}", e.getMessage());
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理任务类型不存在异常
     */
    @ExceptionHandler(TaskTypeNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> handleTaskTypeNotFoundException(TaskTypeNotFoundException e) {
        log.warn("任务类型不存在: {}", e.getMessage());
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理任务状态非法异常
     */
    @ExceptionHandler(InvalidTaskStateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleInvalidTaskStateException(InvalidTaskStateException e) {
        log.warn("任务状态非法: {}", e.getMessage());
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理任务获取异常
     */
    @ExceptionHandler(TaskAcquireException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleTaskAcquireException(TaskAcquireException e) {
        log.error("任务获取失败: {}", e.getMessage(), e);
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理分表路由异常
     */
    @ExceptionHandler(TableRouteException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleTableRouteException(TableRouteException e) {
        log.error("分表路由失败: {}", e.getMessage(), e);
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理序列化异常
     */
    @ExceptionHandler(SerializationException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleSerializationException(SerializationException e) {
        log.error("序列化失败: {}", e.getMessage(), e);
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理数据库异常
     */
    @ExceptionHandler(DatabaseException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleDatabaseException(DatabaseException e) {
        log.error("数据库操作失败: {}", e.getMessage(), e);
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理基础异常
     */
    @ExceptionHandler(BaseException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleBaseException(BaseException e) {
        log.error("业务异常: {}", e.getMessage(), e);
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理参数验证异常（@Valid）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String errorMessage = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        log.warn("参数验证失败: {}", errorMessage);
        return ApiResponse.error(ErrorCode.INVALID_PARAMETER, errorMessage);
    }
    
    /**
     * 处理参数绑定异常
     */
    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleBindException(BindException e) {
        String errorMessage = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        log.warn("参数绑定失败: {}", errorMessage);
        return ApiResponse.error(ErrorCode.INVALID_PARAMETER, errorMessage);
    }
    
    /**
     * 处理非法参数异常
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("非法参数: {}", e.getMessage());
        return ApiResponse.error(ErrorCode.INVALID_PARAMETER, e.getMessage());
    }
    
    /**
     * 处理未知异常
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleException(Exception e) {
        log.error("未知异常: {}", e.getMessage(), e);
        return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, "系统内部错误，请联系管理员");
    }
}
