package com.relatosdepapel.gateway.filter;

/**
 *
 * @author Rolando Cartagena
 */
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class PostTranscriptionFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        // 1. Evaluamos si la petición entrante desde el Front-end es estrictamente un POST
        if (request.getMethod() == HttpMethod.POST) {

            // 2. Leemos el encabezado personalizado que indica el verbo real deseado
            String methodOverride = request.getHeaders().getFirst("X-HTTP-Method-Override");

            if (methodOverride != null && !methodOverride.trim().isEmpty()) {
                try {
                    // Convertimos la cadena de texto (GET, PUT, PATCH, DELETE) al enumerador de Spring
                    HttpMethod targetMethod = HttpMethod.valueOf(methodOverride.toUpperCase().trim());

                    // 3. LA MAGIA DE LA TRANSCRIPCIÓN: Mutamos el método HTTP al vuelo en el contexto reactivo
                    ServerHttpRequest transcribedRequest = request.mutate()
                            .method(targetMethod)
                            .build();

                    // Reemplazamos el intercambio original con la nueva petición transcrita y continuamos el flujo
                    return chain.filter(exchange.mutate().request(transcribedRequest).build());

                } catch (IllegalArgumentException e) {
                    // Si mandan un método inválido, el filtro lo ignora y procesa el POST original
                }
            }
        }

        // Si no es un POST o no trae el encabezado de transcripción, la petición pasa sin alteración
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        // Le asignamos la máxima prioridad posible para que la transcripción ocurra 
        // ANTES de que el Gateway intente enrutar la petición hacia los microservicios
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
