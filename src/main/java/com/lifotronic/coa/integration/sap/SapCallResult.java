package com.lifotronic.coa.integration.sap;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SapCallResult<T> {
    private boolean success;
    private String message;
    private T data;

    public static <T> SapCallResult<T> ok(T data) {
        return new SapCallResult<>(true, null, data);
    }

    public static <T> SapCallResult<T> fail(String message) {
        return new SapCallResult<>(false, message, null);
    }
}
