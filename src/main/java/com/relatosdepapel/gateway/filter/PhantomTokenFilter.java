package com.relatosdepapel.gateway.filter;

/**
 *
 * @author Rolando Cartagena
 */
import jakarta.annotation.PostConstruct;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class PhantomTokenFilter implements GlobalFilter, Ordered {

    private final WebClient.Builder webClientBuilder;

    public PhantomTokenFilter(WebClient.Builder webClientBuilder) {
        this.webClientBuilder = webClientBuilder;
    }

    @PostConstruct
    public void init() {
        System.out.println(">>> PhantomTokenFilter registrado correctamente");
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();

        // Obtenemos el método actual (que ya fue transcripto a GET por el PostTranscriptionFilter si correspondía)
        org.springframework.http.HttpMethod method = request.getMethod();

        // 1. CONDICIÓN DE EXCLUSIÓN INTELIGENTE:
        // - Siempre público si es /auth/
        // - Público si es /catalogue-service/ Y el método final es GET
        if (path.contains("/auth/") || (path.contains("/catalogue-service/") && method == org.springframework.http.HttpMethod.GET)) {
            System.out.println(">>> Acceso público permitido para: " + method + " " + path);
            return chain.filter(exchange);
        }

        // 2. Extraer la cabecera de Autorización para todo lo demás (Rutas protegidas)
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return onError(exchange, "Cabecera Authorization faltante", HttpStatus.UNAUTHORIZED);
        }

        String phantomToken = authHeader.substring(7).trim();

        // 3. Buscar directo en el microservicio de usuarios usando WebClient (como lo tenías configurado global)
        return webClientBuilder.build()
                .get()
                .uri("http://users-service/auth/validate?token=" + phantomToken)
                .retrieve()
                .bodyToMono(String.class)
                .flatMap(jwtToken -> {
                    System.out.println(">>> JWT recibido e inyectado para ruta protegida: " + path);

                    ServerHttpRequest modifiedRequest = request.mutate()
                            .header("accessToken", jwtToken)
                            .build();

                    return chain.filter(exchange.mutate().request(modifiedRequest).build());
                })
                .onErrorResume(e -> {
                    System.err.println(">>> Error validando token en ruta protegida: " + e.getMessage());
                    return onError(exchange, "Token Opaco no válido o expirado", HttpStatus.UNAUTHORIZED);
                });
    }

    private Mono<Void> onError(ServerWebExchange exchange, String err, HttpStatus status) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        String jsonError = String.format("{\"error\": \"%s\", \"status\": %d}", err, status.value());
        DataBuffer buffer = response.bufferFactory().wrap(jsonError.getBytes());

        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1; // Después del PostTranscriptionFilter
    }
}
