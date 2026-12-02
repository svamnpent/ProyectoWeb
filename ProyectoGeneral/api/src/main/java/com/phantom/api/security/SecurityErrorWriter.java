package com.phantom.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.phantom.api.config.AppTime;
import com.phantom.api.exception.ErrorResponse;
import com.phantom.api.exception.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.time.OffsetDateTime;

/**
 * Escribe errores de seguridad (401/403) con el mismo formato JSON que GlobalExceptionHandler.
 */
final class SecurityErrorWriter {

    private SecurityErrorWriter() {
    }

    static void write(HttpServletRequest request, HttpServletResponse response, ObjectMapper mapper,
                      HttpStatus status, String error, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorResponse body = ErrorResponse.builder()
                .timestamp(OffsetDateTime.now(AppTime.ZONA))
                .status(status.value())
                .error(error)
                .message(message)
                .path(request.getRequestURI())
                .codigo(status == HttpStatus.UNAUTHORIZED ? "NO_AUTENTICADO" : "ACCESO_DENEGADO")
                .requestId(RequestIdFilter.getId(request))
                .build();
        mapper.writeValue(response.getOutputStream(), body);
    }
}
