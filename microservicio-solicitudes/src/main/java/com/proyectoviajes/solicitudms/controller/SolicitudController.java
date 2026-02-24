package com.proyectoviajes.solicitudms.controller;

import com.proyectoviajes.solicitudms.dto.ConfirmacionSolicitudDTO;
import com.proyectoviajes.solicitudms.dto.SolicitudRequest;
import com.proyectoviajes.solicitudms.model.Solicitud;
import com.proyectoviajes.solicitudms.model.Tramo; // Importar Tramo
import com.proyectoviajes.solicitudms.service.SolicitudService;
import com.proyectoviajes.solicitudms.service.TramoService; // Importar Service
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/solicitudes")
public class SolicitudController {

    private final SolicitudService solicitudService;
    private final TramoService tramoService; // ✅ 1. Inyectamos TramoService

    // ✅ 2. Agregamos al constructor
    public SolicitudController(SolicitudService solicitudService, TramoService tramoService) {
        this.solicitudService = solicitudService;
        this.tramoService = tramoService;
    }

    // --- Endpoints de Solicitud (Los que ya tenías) ---

    @PostMapping
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Solicitud> registrarSolicitud(
            @RequestBody SolicitudRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String clienteKeycloakId = jwt.getSubject();
        String token = jwt.getTokenValue();
        return ResponseEntity.ok(solicitudService.registrarNuevaSolicitud(request, clienteKeycloakId, token));
    }

    @GetMapping("/seguimiento")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<List<Solicitud>> obtenerSolicitudesCliente(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(solicitudService.obtenerSolicitudesCliente(jwt.getSubject()));
    }

    @PatchMapping("/{id}/confirmar")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<Solicitud> confirmarSolicitud(
            @PathVariable Long id,
            @RequestBody ConfirmacionSolicitudDTO confirmacionDatos,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(solicitudService.confirmarSolicitud(id, confirmacionDatos, jwt.getTokenValue()));
    }

    // --- ✅ 3. NUEVOS ENDPOINTS DE TRAMOS (Movidos aquí para que funcionen sí o sí) ---

    // URL Final: /solicitudes/tramos/{id}/iniciar
    @PatchMapping("/tramos/{id}/iniciar")
    @PreAuthorize("hasAnyRole('TRANSPORTISTA', 'OPERADOR')") // Permisivo para testear
    public ResponseEntity<Tramo> iniciarTramo(@PathVariable Long id) {
        return ResponseEntity.ok(tramoService.registrarInicioTramo(id));
    }

    // URL Final: /solicitudes/tramos/{id}/finalizar
    @PatchMapping("/tramos/{id}/finalizar")
    @PreAuthorize("hasAnyRole('TRANSPORTISTA', 'OPERADOR')")
    public ResponseEntity<Tramo> finalizarTramo(@PathVariable Long id) {
        return ResponseEntity.ok(tramoService.registrarFinTramo(id));
    }

    // URL Final: /solicitudes/tramos?camion=AA111AA
    @GetMapping("/tramos")
    @PreAuthorize("hasAnyRole('TRANSPORTISTA', 'OPERADOR')")
    public ResponseEntity<List<Tramo>> listarTramosDelCamion(@RequestParam String camion) {
        return ResponseEntity.ok(tramoService.obtenerTramosPorCamion(camion));
    }

    // URL: /solicitudes/{id}/entregar
    @PatchMapping("/{id}/entregar")
    @PreAuthorize("hasAnyRole('TRANSPORTISTA', 'OPERADOR')")
    public ResponseEntity<Solicitud> entregarPedido(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) { // ✅ Inyectamos el JWT
        // Pasamos el token al servicio
        return ResponseEntity.ok(solicitudService.marcarComoEntregada(id, jwt.getTokenValue()));
    }

    // URL: GET /solicitudes?estado=PROGRAMADA
    @GetMapping
    @PreAuthorize("hasAnyRole('OPERADOR', 'ADMINISTRADOR')")
    public ResponseEntity<List<Solicitud>> listarSolicitudes(
            @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(solicitudService.listarSolicitudes(estado));
    }

    // 5. Consultar Stock en Depósito (Requisito Operador)
    // URL: GET /solicitudes/depositos/{id}/stock
    @GetMapping("/depositos/{depositoId}/stock")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<List<Tramo>> obtenerStockDeposito(@PathVariable Long depositoId) {
        // Usamos el servicio que ya tenías inyectado
        return ResponseEntity.ok(tramoService.obtenerStockEnDeposito(depositoId));
    }
}