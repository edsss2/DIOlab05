package com.function;

import com.azure.messaging.servicebus.ServiceBusClientBuilder;
import com.azure.messaging.servicebus.ServiceBusMessage;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import com.microsoft.azure.functions.ExecutionContext;
import com.microsoft.azure.functions.HttpMethod;
import com.microsoft.azure.functions.HttpRequestMessage;
import com.microsoft.azure.functions.HttpResponseMessage;
import com.microsoft.azure.functions.HttpStatus;
import com.microsoft.azure.functions.annotation.AuthorizationLevel;
import com.microsoft.azure.functions.annotation.FunctionName;
import com.microsoft.azure.functions.annotation.HttpTrigger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Optional;

public class GeradorCodigoBarras {

    // Instância única do Jackson configurada para datas
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final String queueName = "gerador-codigo-barras";

    @FunctionName("barcode-generate")
    public HttpResponseMessage run(
            @HttpTrigger(
                name = "req",
                methods = {HttpMethod.POST},
                authLevel = AuthorizationLevel.FUNCTION)
                HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {

        try {
            // 1. Leitura do Corpo da Requisição
            String requestBody = request.getBody().orElse("");
            if (requestBody.isEmpty()) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("Corpo da requisição não pode estar vazio")
                        .build();
            }

            JsonNode data = MAPPER.readTree(requestBody);
            String valor = data.has("valor") ? data.get("valor").asText() : null;
            String dataVencimento = data.has("dataVencimento") ? data.get("dataVencimento").asText() : null;

            // 2. Validação dos dados de entrada
            if (valor == null || valor.trim().isEmpty() || dataVencimento == null || dataVencimento.trim().isEmpty()) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("Os campos valor e dataVencimento são obrigatórios")
                        .build();
            }

            // 3. Validar formato da Data de Vencimento (YYYY-MM-DD)
            LocalDate dateObj;
            try {
                dateObj = LocalDate.parse(dataVencimento, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            } catch (DateTimeParseException e) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("Data de Vencimento inválida. Use o formato yyyy-MM-dd")
                        .build();
            }
            String dateStr = dateObj.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

            // 4. Conversão do Valor para centavos e formatação até 8 dígitos
            BigDecimal valorDecimal;
            try {
                valorDecimal = new BigDecimal(valor);
            } catch (NumberFormatException e) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                        .body("Valor inválido")
                        .build();
            }
            
            int valorCentavos = valorDecimal.multiply(BigDecimal.TEN).intValue();
            String valorStr = String.format("%08d", valorCentavos); // Formata com zeros à esquerda

            // 5. Montagem do BarcodeData (Preenchimento para ter 44 caracteres)
            String bankCode = "008";
            String baseCode = bankCode + dateStr + valorStr;
            String barcodeData;
            
            if (baseCode.length() < 44) {
                // Equivalente ao PadRight(44, '0') do C#
                barcodeData = String.format("%-44s", baseCode).replace(' ', '0');
            } else {
                barcodeData = baseCode.substring(0, 44);
            }
            
            context.getLogger().info("Barcode gerado: " + barcodeData);

            // 6. Geração da Imagem do Código de Barras com ZXing (CODE_128)
            Code128Writer barcodeWriter = new Code128Writer();
            BitMatrix bitMatrix = barcodeWriter.encode(barcodeData, BarcodeFormat.CODE_128, 600, 200); // Resolução 600x200
            BufferedImage image = MatrixToImageWriter.toBufferedImage(bitMatrix);

            // 7. Conversão da imagem para Base64
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", baos);
            String base64String = Base64.getEncoder().encodeToString(baos.toByteArray());

            // 8. Criação do Objeto de Resposta
            var resultObject = new BoletoResponse(
                barcodeData,
                valorDecimal,
                LocalDate.now().plusDays(5),
                base64String
            );

            // 9. Envio para a Fila do Service Bus (Fallback)
            String connectionString = System.getenv("ServiceBusConnectionString");
            if (connectionString != null && !connectionString.isEmpty()) {
                sendFileFallback(resultObject, connectionString, queueName, context);
            } else {
                context.getLogger().warning("ServiceBusConnectionString não está configurada no ambiente local.");
            }

            // 10. Retorno HTTP
            String jsonResponse = MAPPER.writeValueAsString(resultObject);
            return request.createResponseBuilder(HttpStatus.OK)
                    .header("Content-Type", "application/json")
                    .body(jsonResponse)
                    .build();

        } catch (Exception ex) {
            context.getLogger().severe("Erro interno: " + ex.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Ocorreu um erro ao processar a requisição.")
                    .build();
        }
    }

    private void sendFileFallback(BoletoResponse resultObject, String serviceBusConnectionString, String queueName, ExecutionContext context) {
        try {
            String messageBody = MAPPER.writeValueAsString(resultObject);

            try (ServiceBusSenderClient sender = new ServiceBusClientBuilder()
                    .connectionString(serviceBusConnectionString)
                    .sender()
                    .queueName(queueName)
                    .buildClient()) {

                ServiceBusMessage message = new ServiceBusMessage(messageBody);
                sender.sendMessage(message);

                context.getLogger().info("Mensagem enviada para a fila " + queueName);
            }
        } catch (Exception e) {
            context.getLogger().severe("Erro ao enviar mensagem para o Service Bus: " + e.getMessage());
        }
    }

    // O uso de Record torna a criação de DTOs muito mais limpa no Java
    public record BoletoResponse(
        String barcode, 
        java.math.BigDecimal valorOriginal, 
        java.time.LocalDate dataVencimento, 
        String imagemBase64
    ) {}
}