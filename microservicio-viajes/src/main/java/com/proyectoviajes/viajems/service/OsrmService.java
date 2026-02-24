package com.proyectoviajes.viajems.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.Locale; // IMPORTANTE

@Service
public class OsrmService {

    private final RestTemplate restTemplate;
    private final String osrmBaseUrl;

    public OsrmService(RestTemplate restTemplate, @Value("${osrm.base-url}") String osrmBaseUrl) {
        this.restTemplate = restTemplate;
        this.osrmBaseUrl = osrmBaseUrl;
    }

    /**
     * Calcula la ruta y distancia entre dos puntos usando OSRM.
     * * CORRECCIÓN IMPORTANTE:
     * 1. Usamos Locale.US para asegurar que los decimales sean puntos (ej: -34.5) y no comas (-34,5).
     * 2. OSRM espera el formato: /lon,lat;lon,lat
     */
    public String getRouteDistance(double latOrigin, double lonOrigin, double latDest, double lonDest) {

        // Formateamos la URL asegurando Locale.US (Puntos para decimales)
        // Orden requerido por OSRM: Longitud, Latitud
        String url = String.format(Locale.US, "%s/route/v1/driving/%f,%f;%f,%f?overview=false",
                osrmBaseUrl,
                lonOrigin, latOrigin,  // Origen: Longitud primero, luego Latitud
                lonDest, latDest       // Destino: Longitud primero, luego Latitud
        );

        // Imprimimos la URL en consola para depurar si vuelve a fallar
        System.out.println("🚗 Consultando OSRM: " + url);

        return restTemplate.getForObject(url, String.class);
    }
}