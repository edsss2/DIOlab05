package com.function;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.azure.functions.ExecutionContext;
import com.microsoft.azure.functions.HttpMethod;
import com.microsoft.azure.functions.HttpRequestMessage;
import com.microsoft.azure.functions.HttpResponseMessage;
import com.microsoft.azure.functions.HttpStatus;
import com.microsoft.azure.functions.annotation.AuthorizationLevel;
import com.microsoft.azure.functions.annotation.FunctionName;
import com.microsoft.azure.functions.annotation.HttpTrigger;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;

public class ValidaBoleto {

    // Reaproveitamos o Jackson para lidar com a leitura e escrita de JSON
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @FunctionName("barcode-validate")
    public HttpResponseMessage run(
            @HttpTrigger(
                name = "req",
                methods = {HttpMethod.POST},
                authLevel = AuthorizationLevel.FUNCTION)
                HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {

        context.getLogger().info("Iniciando a validação do código de barras...");

        try {
            String requestBody = request.getBody().orElse("");
            if (requestBody.isEmpty()) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("O campo barcode é obrigatório")
                        .build();
            }

            JsonNode data = MAPPER.readTree(requestBody);
            String barcodeData = data.has("barcode") ? data.get("barcode").asText() : null;

            if (barcodeData == null || barcodeData.trim().isEmpty()) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("O campo barcode é obrigatório")
                        .build();
            }

            if (barcodeData.length() != 44) {
                // Equivalente ao tipo anônimo do C# usando Map
                Map<String, Object> result = Map.of(
                        "valido", false,
                        "mensagem", "O campo barcode deve ter 44 caracteres"
                );
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .header("Content-Type", "application/json")
                        .body(MAPPER.writeValueAsString(result))
                        .build();
            }

            String datePart = barcodeData.substring(3, 11); 
            LocalDate dateObj;
            
            try {
                dateObj = LocalDate.parse(datePart, DateTimeFormatter.ofPattern("yyyyMMdd"));
            } catch (DateTimeParseException e) {
                Map<String, Object> result = Map.of(
                        "valido", false,
                        "mensagem", "Data de Vencimento inválida"
                );
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .header("Content-Type", "application/json")
                        .body(MAPPER.writeValueAsString(result))
                        .build();
            }

            Map<String, Object> resultOk = Map.of(
                    "valido", true,
                    "mensagem", "Boleto válido",
                    "vencimento", dateObj.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
            );

            return request.createResponseBuilder(HttpStatus.OK)
                    .header("Content-Type", "application/json")
                    .body(MAPPER.writeValueAsString(resultOk))
                    .build();

        } catch (Exception e) {
            context.getLogger().severe("Erro na validação: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Erro interno ao processar a validação.")
                    .build();
        }
    }
}