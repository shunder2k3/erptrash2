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
import java.util.Map;

/**
 * gRPC client for calling wms-service (erp.wms.WMSService/StockIn).
 * Uses JSON codec matching the server's raw codec approach.
 */
@Slf4j
@Component
public class WmsGrpcClient {

    @GrpcClient("wms-service")
    private Channel wmsChannel;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Call WMS.StockIn to create stock move when GRN is posted.
     */
    public Map<String, Object> stockIn(String orgId, String warehouseId, String itemId,
                                        double qty, double unitCost,
                                        String sourceModule, String sourceDocId) {
        Map<String, Object> request = Map.of(
                "org_id", orgId,
                "warehouse_id", warehouseId,
                "item_id", itemId,
                "qty", qty,
                "unit_cost", unitCost,
                "source_module", sourceModule,
                "source_doc_id", sourceDocId
        );

        return invoke("erp.wms.WMSService", "StockIn", request);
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
                    wmsChannel, method, CallOptions.DEFAULT, reqBytes);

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
