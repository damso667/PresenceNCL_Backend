package com.example.presencencl_backend.exception;

import com.example.presencencl_backend.enumerate.CodeErreur;
import lombok.Getter;

/**
 * Exception metier : convertie par GlobalExceptionHandler en ApiResponse avec le bon statut HTTP.
 */
@Getter
public class ApiException extends RuntimeException {

    private final CodeErreur code;

    public ApiException(CodeErreur code) {
        this(code, code.getMessageParDefaut());
    }

    public ApiException(CodeErreur code, String message) {
        super(message);
        this.code = code;
    }
}
