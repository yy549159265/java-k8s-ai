package com.k8s.ai.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> {
    private Integer code;    // 状态码
    private String message; // 提示信息
    private T data;         // 返回数据
    private Long timestamp; // 时间戳

    public static <T> Result<T> success(T data,String msg) {
        return new Result<>(200, msg, data, System.currentTimeMillis());
    }
    public static <T> Result<T> error(int code, String msg, T data) {
        return new Result<>(code, msg, data, System.currentTimeMillis());
    }

    public static <T> Result<T> error(String msg) {
        return error(500, msg, null);
    }
    public static <T> Result<T> error(int code, String msg) {
        return error(code, msg, null);
    }

    public static <T> Result<T> success(String msg) {
        return success(null, msg);
    }

    public static <T> Result<T> success(T data) {
        return success(data, "success");
    }
}
