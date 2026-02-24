package com.proyectoviajes.solicitudms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory; // ✅ Importante
import org.springframework.web.client.RestTemplate;

import java.util.Collections;

@Configuration
public class InternalClientConfig {

    @Bean
    public RestTemplate internalRestTemplate() {
        // 1. Creamos la fábrica que soporta PATCH (usando Apache HttpClient)
        HttpComponentsClientHttpRequestFactory requestFactory = new HttpComponentsClientHttpRequestFactory();

        // 2. Se la pasamos al constructor de RestTemplate
        RestTemplate restTemplate = new RestTemplate(requestFactory);

        // 3. Mantenemos tu interceptor de seguridad
        restTemplate.setInterceptors(Collections.singletonList(new TokenRelayInterceptor()));

        return restTemplate;
    }
}