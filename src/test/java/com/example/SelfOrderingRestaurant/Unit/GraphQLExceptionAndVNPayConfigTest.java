package com.example.SelfOrderingRestaurant.Unit;

import com.example.SelfOrderingRestaurant.Config.VNPayConfig;
import com.example.SelfOrderingRestaurant.Exception.AuthorizationException;
import com.example.SelfOrderingRestaurant.Exception.NoStaffOnShiftException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.GraphQL.GraphQLExceptionResolver;
import graphql.GraphQLError;
import graphql.Scalars;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.MergedField;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.schema.DataFetchingEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GraphQLExceptionAndVNPayConfigTest {

    static class ExposeResolver extends GraphQLExceptionResolver {
        GraphQLError resolve(Throwable ex, DataFetchingEnvironment env) {
            return resolveToSingleError(ex, env);
        }
    }

    @Test
    void graphQLExceptionResolver_mapsBusinessAndUnknownExceptionsCorrectly() {
        ExposeResolver resolver = new ExposeResolver();
        DataFetchingEnvironment env = mock(DataFetchingEnvironment.class);
        Field field = new Field("createOrder");
        when(env.getField()).thenReturn(field);
        when(env.getMergedField()).thenReturn(MergedField.newMergedField(field).build());
        when(env.getExecutionStepInfo()).thenReturn(
                ExecutionStepInfo.newExecutionStepInfo().type(Scalars.GraphQLString).path(ResultPath.rootPath()).build());

        GraphQLError noStaff = resolver.resolve(new NoStaffOnShiftException("Hiện không có nhân viên"), env);
        assertThat(noStaff.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(noStaff.getExtensions()).containsEntry("code", NoStaffOnShiftException.CODE);

        GraphQLError notFound = resolver.resolve(new RuntimeException(new ResourceNotFoundException("Not found")), env);
        assertThat(notFound.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);

        GraphQLError unauth = resolver.resolve(new AuthenticationCredentialsNotFoundException("No token"), env);
        assertThat(unauth.getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);

        GraphQLError forbidden = resolver.resolve(new AccessDeniedException("Denied"), env);
        assertThat(forbidden.getErrorType()).isEqualTo(ErrorType.FORBIDDEN);

        GraphQLError authz = resolver.resolve(new AuthorizationException("Forbidden"), env);
        assertThat(authz.getErrorType()).isEqualTo(ErrorType.FORBIDDEN);

        GraphQLError validation = resolver.resolve(new ValidationException("Invalid input"), env);
        assertThat(validation.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);

        assertThat(resolver.resolve(new RuntimeException("Unknown"), env)).isNull();
    }

    @Test
    void vnPayConfig_hashesFieldsAndHandlesNullGracefully() throws Exception {
        new VNPayConfig("TMN123", "SECRET_KEY_TEST", "https://sandbox.vnpayment.vn", "http://localhost:5173");
        Map<String, String> fields = new HashMap<>();
        fields.put("vnp_TxnRef", "101");
        fields.put("vnp_Amount", "5000000");
        fields.put("vnp_Empty", "");

        String hash = VNPayConfig.hashAllFields(fields);
        assertThat(hash).hasSize(128).matches("[0-9a-f]+");
        assertThat(VNPayConfig.hmacSHA512(null, "data")).isEmpty();
        assertThat(VNPayConfig.getRandomNumber(8)).hasSize(8).matches("\\d{8}");
    }
}
