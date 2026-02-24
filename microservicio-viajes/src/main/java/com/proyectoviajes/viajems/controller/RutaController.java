package com.proyectoviajes.viajems.controller;

import com.proyectoviajes.viajems.dto.CalculoEstimadoResponse;
import com.proyectoviajes.viajems.dto.DepositoDTO; // Asegurate de tener este DTO
import com.proyectoviajes.viajems.dto.RutaCalculoDTO;
import com.proyectoviajes.viajems.dto.RutaSugeridaDTO;
import com.proyectoviajes.viajems.service.CalculoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate; // Import necesario

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/rutas")
public class RutaController {

    private final CalculoService calculoService;
    private final RestTemplate restTemplate; // 1. Inyectamos RestTemplate para llamar a Inventario

    @Value("${viajes.default.cost-per-km:10.0}")
    private double costPerKm;

    @Value("${viajes.default.avg-speed-kmh:50.0}")
    private double avgSpeedKmh;

    // Variable para la URL de Inventario (Con valor por defecto si no está en properties)
    @Value("${microservices.inventario.url:http://ms-inventario:8085}")
    private String inventarioUrl;

    // Actualizamos el Constructor
    public RutaController(CalculoService calculoService, RestTemplate restTemplate) {
        this.calculoService = calculoService;
        this.restTemplate = restTemplate;
    }

    @PostMapping("/estimacion")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<CalculoEstimadoResponse> obtenerEstimacion(@RequestBody RutaCalculoDTO request) {
        CalculoEstimadoResponse response = calculoService.calcularEstimacionRuta(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/sugeridas")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<List<RutaSugeridaDTO>> obtenerRutasSugeridas(
            @RequestParam("origenLat") double origenLat,
            @RequestParam("origenLon") double origenLon,
            @RequestParam("destinoLat") double destinoLat,
            @RequestParam("destinoLon") double destinoLon,
            // 1. Agregamos esto para leer el token entrante
            jakarta.servlet.http.HttpServletRequest request
    ) {
        List<RutaSugeridaDTO> alternativas = new ArrayList<>();

        // --- OPCIÓN 1: RUTA DIRECTA (Igual que antes) ---
        double distDirecta = haversineKm(origenLat, origenLon, destinoLat, destinoLon);
        double costoDirecto = distDirecta * costPerKm;
        double tiempoDirecto = distDirecta / avgSpeedKmh;

        RutaSugeridaDTO opcion1 = new RutaSugeridaDTO();
        opcion1.setDescripcion("Ruta Directa");
        opcion1.setDistanciaKm(distDirecta);
        opcion1.setCostoEstimado(costoDirecto);
        opcion1.setTiempoEstimadoHoras((long) Math.round(tiempoDirecto));

        List<double[]> puntos1 = new ArrayList<>();
        puntos1.add(new double[]{origenLat, origenLon});
        puntos1.add(new double[]{destinoLat, destinoLon});
        opcion1.setPuntosRuta(puntos1);

        alternativas.add(opcion1);

        // --- OPCIÓN 2: RUTA LOGÍSTICA REAL (Buscando Depósito Real) ---

        double midLat = (origenLat + destinoLat) / 2;
        double midLon = (origenLon + destinoLon) / 2;

        DepositoDTO mejorDeposito = null;
        try {
            // 2. Preparamos el Header con el Token
            String token = request.getHeader(org.springframework.http.HttpHeaders.AUTHORIZATION);
            org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
            headers.set(org.springframework.http.HttpHeaders.AUTHORIZATION, token);
            org.springframework.http.HttpEntity<Void> entity = new org.springframework.http.HttpEntity<>(headers);

            // 3. Hacemos la llamada usando exchange (que permite headers) en vez de getForObject
            ResponseEntity<DepositoDTO[]> response = restTemplate.exchange(
                    inventarioUrl + "/depositos",
                    org.springframework.http.HttpMethod.GET,
                    entity,
                    DepositoDTO[].class
            );

            DepositoDTO[] todosLosDepositos = response.getBody();

            // C. Algoritmo de cercanía
            if (todosLosDepositos != null) {
                double menorDistanciaAlCentro = Double.MAX_VALUE;

                for (DepositoDTO dep : todosLosDepositos) {
                    double distAlCentro = haversineKm(midLat, midLon, dep.getLatitud(), dep.getLongitud());

                    if (distAlCentro < menorDistanciaAlCentro) {
                        menorDistanciaAlCentro = distAlCentro;
                        mejorDeposito = dep;
                    }
                }
            }
        } catch (Exception e) {
            // Imprimimos el error para que lo veas en la consola si vuelve a fallar
            System.err.println(" Error buscando depósitos: " + e.getMessage());
        }

        // D. Si encontramos depósito, creamos la opción 2
        if (mejorDeposito != null) {
            double tramoA = haversineKm(origenLat, origenLon, mejorDeposito.getLatitud(), mejorDeposito.getLongitud());
            double tramoB = haversineKm(mejorDeposito.getLatitud(), mejorDeposito.getLongitud(), destinoLat, destinoLon);

            double distAlternativa = tramoA + tramoB;
            double costoAlternativo = distAlternativa * costPerKm;
            double tiempoAlternativo = distAlternativa / avgSpeedKmh;

            RutaSugeridaDTO opcion2 = new RutaSugeridaDTO();
            opcion2.setDescripcion("Vía " + mejorDeposito.getNombre() + " (ID: " + mejorDeposito.getId() + ")");
            opcion2.setDistanciaKm(distAlternativa);
            opcion2.setCostoEstimado(costoAlternativo);
            opcion2.setTiempoEstimadoHoras((long) Math.round(tiempoAlternativo));

            List<double[]> puntos2 = new ArrayList<>();
            puntos2.add(new double[]{origenLat, origenLon});
            puntos2.add(new double[]{mejorDeposito.getLatitud(), mejorDeposito.getLongitud()});
            puntos2.add(new double[]{destinoLat, destinoLon});
            opcion2.setPuntosRuta(puntos2);

            alternativas.add(opcion2);
        }

        return ResponseEntity.ok(alternativas);
    }

    // Haversine formula
    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        double distance = R * c;
        return Math.round(distance * 1000.0) / 1000.0;
    }
}