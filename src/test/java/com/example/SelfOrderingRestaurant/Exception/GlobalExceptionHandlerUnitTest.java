package com.example.SelfOrderingRestaurant.Exception;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerUnitTest {

    private final GlobalExeptionHandler handler = new GlobalExeptionHandler();

    @SuppressWarnings("unchecked")
    private Map<String, Object> bodyOf(ResponseEntity<Object> response) {
        return (Map<String, Object>) response.getBody();
    }

    @Test
    void customExceptions_exposeMessagesAndAttendanceErrors() {
        assertThat(new AuthorizationException("no auth").getMessage()).isEqualTo("no auth");
        assertThat(new BadRequestException("bad").getMessage()).isEqualTo("bad");
        assertThat(new ForbiddenException("forbid").getMessage()).isEqualTo("forbid");
        assertThat(new NoStaffOnShiftException("no staff").getMessage()).isEqualTo("no staff");
        assertThat(new ResourceNotFoundException("not found").getMessage()).isEqualTo("not found");
        assertThat(new TableNotFoundException("missing table").getMessage()).isEqualTo("missing table");
        assertThat(new UnauthorizedException("unauth").getMessage()).isEqualTo("unauth");
        assertThat(new ValidationException("invalid").getMessage()).isEqualTo("invalid");
        assertThat(new JwtExceptionHelper()).isNotNull();

        AttendanceException defaultAtt = new AttendanceException(AttendanceError.NO_FACE);
        assertThat(defaultAtt.getMessage()).isEqualTo(AttendanceError.NO_FACE.defaultMessage());
        AttendanceException customAtt = new AttendanceException(AttendanceError.FACE_MISMATCH, "custom msg");
        assertThat(customAtt.getError()).isEqualTo(AttendanceError.FACE_MISMATCH);
        assertThat(customAtt.getMessage()).isEqualTo("custom msg");
    }

    @Test
    void handlers_mapExpectedStatusesAndCodes() throws Exception {
        assertThat(handler.handleResourceNotFoundException(new ResourceNotFoundException("NF")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(handler.handleValidationException(new ValidationException("VE")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(handler.handleForbiddenException(new ForbiddenException("FB")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Object> att = handler.handleAttendanceException(new AttendanceException(AttendanceError.SPOOF_DETECTED));
        assertThat(att.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(bodyOf(att).get("code")).isEqualTo("SPOOF_DETECTED");

        // MethodArgumentNotValidException with and without field errors
        MethodParameter param = new MethodParameter(GlobalExeptionHandler.class.getDeclaredMethods()[0], -1);
        BeanPropertyBindingResult withErr = new BeanPropertyBindingResult(new Object(), "dto");
        withErr.addError(new FieldError("dto", "phone", "must not be blank"));
        ResponseEntity<Object> validResp = handler.handleMethodArgumentNotValid(new MethodArgumentNotValidException(param, withErr));
        assertThat(bodyOf(validResp).get("message")).isEqualTo("phone: must not be blank");

        BeanPropertyBindingResult emptyErr = new BeanPropertyBindingResult(new Object(), "dto");
        ResponseEntity<Object> validEmpty = handler.handleMethodArgumentNotValid(new MethodArgumentNotValidException(param, emptyErr));
        assertThat(bodyOf(validEmpty).get("message")).isEqualTo("Dữ liệu không hợp lệ");

        // Malformed request variants
        assertThat(bodyOf(handler.handleMalformedRequest(
                new MethodArgumentTypeMismatchException("abc", Integer.class, "id", param, null))).get("message"))
                .isEqualTo("Giá trị không hợp lệ cho tham số id");
        assertThat(bodyOf(handler.handleMalformedRequest(
                new MissingServletRequestParameterException("type", "String"))).get("message"))
                .isEqualTo("Thiếu tham số type");
        assertThat(bodyOf(handler.handleMalformedRequest(
                new MissingServletRequestPartException("image"))).get("message"))
                .isEqualTo("Thiếu phần dữ liệu image");
        assertThat(bodyOf(handler.handleMalformedRequest(
                new HttpMessageNotReadableException("bad json",
                        new MockHttpInputMessage("{".getBytes(StandardCharsets.UTF_8))))).get("message"))
                .isEqualTo("Dữ liệu gửi lên không đúng định dạng");

        assertThat(handler.handleBadRequest(new BadRequestException("bad")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(handler.handleTableNotFound(new TableNotFoundException("t")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(handler.handleNoResource(new NoResourceFoundException(HttpMethod.GET, "/x")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("DELETE")).getStatusCode())
                .isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(handler.handleBadCredentials(new BadCredentialsException("bad")).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleBadCredentials(new UsernameNotFoundException("no")).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleDisabled(new DisabledException("disabled")).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleUnauthorized(new UnauthorizedException("unauth")).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleAccessDenied(new AccessDeniedException("denied")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Object> global = handler.handleGlobalException(new RuntimeException("secret stacktrace"));
        assertThat(global.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(bodyOf(global).get("message")).isEqualTo("Lỗi hệ thống, vui lòng thử lại sau");
    }
}
