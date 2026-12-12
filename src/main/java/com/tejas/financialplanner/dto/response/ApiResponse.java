package com.tejas.financialplanner.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/** The standard API response envelope: code and data are left out when empty. */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonPropertyOrder({"code", "message", "success", "data"})
public record ApiResponse(String code, String message, boolean success, Object data) {

    public static ApiResponse error(String code, String message) {
        return new ApiResponse(code, message, false, null);
    }

    public static ApiResponse error(String code, String message, Object data) {
        return new ApiResponse(code, message, false, data);
    }
}
