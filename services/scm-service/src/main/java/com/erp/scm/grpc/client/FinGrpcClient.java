package com.erp.scm.grpc.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.MethodDescriptor;
import io.grpc.stub.ClientCalls;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * gRPC client for calling fin-service (erp.fin.FinanceService/CreateJournalEntry).
 * Used when vendor invoice is 3-way matched → create AP journal entry.
 */
@Slf4j
@Component
public class FinGrpcClient {

    @GrpcClient("fin-service")
    private Channel finChannel;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Create AP Journal Entry via FIN service.
     * Debit: Expense account, Credit: AP account (Payable)
     */
    public Map<String, Object> createJournalEntry(String orgId, String entryDate, String postingDate,
                                                   String description, String sourceModule,
                                                   String sourceDocId, BigDecimal amount) {
        // Build JE request with 2 lines (simplified - in production, accounts would be configurable)
        List<Map<String, Object>> lines = List.of(
                Map.of(
                        "account_id", "00000000-0000-0000-0000-000000000000", // Placeholder expense account
                        "debit", amount,
                        "credit", BigDecimal.ZERO,
                        "description", "AP - " + description
                ),
                Map.of(
                        "account_id", "00000000-0000-0000-0000-000000000000", // Placeholder AP account
                        "debit", BigDecimal.ZERO,
                        "credit", amount,
                        "description", "AP - " + description
                )
        );

        Map<String, Object> request = new HashMap<>();
        request.put("org_id", orgId);
        request.put("entry_date", entryDate);
        request.put("posting_date", postingDate);
        request.put("description", description);
        request.put("currency", "VND");
        request.put("exchange_rate", 1);
        request.put("source_module", sourceModule);
        request.put("source_doc_id", sourceDocId);
        request.put("lines", lines);

        return invoke("erp.fin.FinanceService", "CreateJournalEntry", request);
    }

    private Map<String, Object> invoke(String serviceName, String methodName, Map<String, Object> request) {
        try {
            byte[] reqBytes = objectMapper.writeValueAsBytes(request);

            MethodDescriptor<byte[], byte[]> method = MethodDescriptor.<byte[], byte[]>newBuilder()
                    .setType(MethodDescriptor.MethodType.UNARY)
                    .setFullMethodName(serviceName + "/" + methodName)
                    .setRequestMarshaller(new ByteMarshaller())
                    .setResponseMarshaller(new ByteMarshaller())
                    .build();

            byte[] respBytes = ClientCalls.blockingUnaryCall(
                    finChannel, method, CallOptions.DEFAULT, reqBytes);

            return objectMapper.readValue(respBytes, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.error("gRPC call {}/{} failed: {}", serviceName, methodName, e.getMessage());
            throw new RuntimeException("gRPC call failed: " + e.getMessage(), e);
        }
    }

    static class ByteMarshaller implements MethodDescriptor.Marshaller<byte[]> {
        @Override
        public InputStream stream(byte[] value) {
            return new ByteArrayInputStream(value);
        }

        @Override
        public byte[] parse(InputStream stream) {
            try {
                return stream.readAllBytes();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }
}
