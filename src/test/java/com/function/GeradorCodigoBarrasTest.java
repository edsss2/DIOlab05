package com.function;

import com.microsoft.azure.functions.*;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.util.*;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit test for Function class.
 */
public class GeradorCodigoBarrasTest {
    
    /**
     * Unit test for HttpTriggerJava method.
     */
    @Test
    public void testHttpTriggerJava() throws Exception {
        // Setup
        @SuppressWarnings("unchecked")
        final HttpRequestMessage<Optional<String>> req = mock(HttpRequestMessage.class);

        // 1. Parâmetros de query não são mais usados pela nossa regra de negócio, mas mantemos o mock vazio
        final Map<String, String> queryParams = new HashMap<>();
        doReturn(queryParams).when(req).getQueryParameters();

        // 2. A MÁGICA ACONTECE AQUI: Simulamos o envio de um JSON válido no corpo da requisição POST
        String jsonSimulado = "{\n" +
                              "  \"valor\": \"150.50\",\n" +
                              "  \"dataVencimento\": \"2026-03-25\"\n" +
                              "}";
        final Optional<String> queryBody = Optional.of(jsonSimulado);
        doReturn(queryBody).when(req).getBody();

        // 3. Configuração do Mock para o construtor da resposta HTTP
        doAnswer(new Answer<HttpResponseMessage.Builder>() {
            @Override
            public HttpResponseMessage.Builder answer(InvocationOnMock invocation) {
                HttpStatus status = (HttpStatus) invocation.getArguments()[0];
                return new HttpResponseMessageMock.HttpResponseMessageBuilderMock().status(status);
            }
        }).when(req).createResponseBuilder(any(HttpStatus.class));

        // 4. Configuração do Log do ambiente de teste
        final ExecutionContext context = mock(ExecutionContext.class);
        doReturn(Logger.getGlobal()).when(context).getLogger();

        // Invoke (Executa a sua Azure Function passando a nossa requisição forjada)
        final HttpResponseMessage ret = new GeradorCodigoBarras().run(req, context);

        // Verify (Garante que a função processou o JSON e retornou 200 OK)
        assertEquals(HttpStatus.OK, ret.getStatus());
    }
}