package com.proyectoviajes.inventarioms.controller;

import com.proyectoviajes.inventarioms.model.Camion;
import com.proyectoviajes.inventarioms.repository.CamionRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/camiones")
public class CamionController {

    private final CamionRepository camionRepository;

    public CamionController(CamionRepository camionRepository) {
        this.camionRepository = camionRepository;
    }

    /**
     * Registrar un nuevo camión en la flota.
     * Requisito TPI: Carga de camiones por el Operador.
     */
    @PostMapping
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<Camion> crearCamion(@RequestBody Camion camion) {
        // Aquí podrías validar si el transportistaKeycloakId existe llamando al MS Usuarios
        return ResponseEntity.ok(camionRepository.save(camion));
    }

    /**
     * Listar camiones.
     * Si no viene nada, devuelve todos.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('OPERADOR', 'ADMINISTRADOR')")
    public ResponseEntity<List<Camion>> obtenerCamiones(
            @RequestParam(required = false) Boolean disponible) {

        if (disponible != null) {
            // Si el usuario pidió filtrar, usamos el método específico
            return ResponseEntity.ok(camionRepository.findByDisponible(disponible));
        }
        // Si no pidió nada, devolvemos todo
        return ResponseEntity.ok(camionRepository.findAll());
    }

    /**
     * Consultar datos de un camión específico por su patente/dominio.
     */
    @GetMapping("/{dominio}")
    @PreAuthorize("hasAnyRole('OPERADOR', 'ADMINISTRADOR', 'TRANSPORTISTA')")
    public ResponseEntity<Camion> obtenerCamionPorDominio(@PathVariable String dominio) {
        return camionRepository.findById(dominio)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Actualizar datos de un camión (ej. cambiar costos o disponibilidad).
     * Requisito TPI: Actualizar camiones.
     */
    @PutMapping("/{dominio}")
    @PreAuthorize("hasRole('OPERADOR')")
    public ResponseEntity<Camion> actualizarCamion(@PathVariable String dominio, @RequestBody Camion camionDetalles) {
        return camionRepository.findById(dominio)
                .map(camion -> {
                    // Actualizamos los campos permitidos
                    camion.setCapacidadPesoKg(camionDetalles.getCapacidadPesoKg());
                    camion.setCapacidadVolumenM3(camionDetalles.getCapacidadVolumenM3());
                    camion.setDisponible(camionDetalles.getDisponible());
                    camion.setCostoBaseKm(camionDetalles.getCostoBaseKm());
                    camion.setConsumoCombustiblePromedioLts(camionDetalles.getConsumoCombustiblePromedioLts());
                    camion.setTransportistaKeycloakId(camionDetalles.getTransportistaKeycloakId());

                    return ResponseEntity.ok(camionRepository.save(camion));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Eliminar un camión de la flota.
     */
    @DeleteMapping("/{dominio}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> eliminarCamion(@PathVariable String dominio) {
        if (!camionRepository.existsById(dominio)) {
            return ResponseEntity.notFound().build();
        }
        camionRepository.deleteById(dominio);
        return ResponseEntity.noContent().build();
    }

    /**
     * Endpoint para cambiar la disponibilidad (Usado por MS-SOLICITUDES).
     * Body esperado: true/fals
     */
    @PatchMapping("/{dominio}/disponibilidad")
    @PreAuthorize("hasAnyRole('OPERADOR', 'SYSTEM')") // SYSTEM o rol interno si usas client-credentials
    public ResponseEntity<Camion> cambiarDisponibilidad(
            @PathVariable String dominio,
            @RequestBody Boolean nuevaDisponibilidad) {

        return camionRepository.findById(dominio)
                .map(camion -> {
                    camion.setDisponible(nuevaDisponibilidad);
                    return ResponseEntity.ok(camionRepository.save(camion));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}