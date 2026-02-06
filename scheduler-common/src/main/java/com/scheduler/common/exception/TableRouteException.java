package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 分表路由异常
 */
public class TableRouteException extends BaseException {
    
    public TableRouteException(String message) {
        super(ErrorCode.TABLE_ROUTE_ERROR.getCode(), message);
    }
    
    public TableRouteException(String message, Throwable cause) {
        super(ErrorCode.TABLE_ROUTE_ERROR.getCode(), message, cause);
    }
}
