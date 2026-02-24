package com.proyectoviajes.solicitudms.service;

import com.proyectoviajes.solicitudms.model.Tramo;
import com.proyectoviajes.solicitudms.repository.TramoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class TramoService {

    private final TramoRepository tramoRepository;

    public TramoService(TramoRepository tramoRepository) {
        this.tramoRepository = tramoRepository;
    }

    /**
     * El Transportista marca que ARRANCÓ el viaje.
     */
    @Transactional
    public Tramo registrarInicioTramo(Long tramoId) {
        Tramo tramo = tramoRepository.findById(tramoId)
                .orElseThrow(() -> new RuntimeException("Tramo no encontrado"));

        if (!"ASIGNADO".equals(tramo.getEstado())) {
            throw new IllegalStateException("Solo se puede iniciar un tramo en estado ASIGNADO. Estado actual: " + tramo.getEstado());
        }

        tramo.setEstado("INICIADO"); // O "EN_CURSO"
        tramo.setFechaHoraInicioReal(LocalDateTime.now());

        return tramoRepository.save(tramo);
    }

    /**
     * El Transportista marca que LLEGÓ a destino.
     * AUTOMATIZACIÓN: Si hay un siguiente tramo pendiente, lo habilita (ASIGNADO).
     */
    @Transactional
    public Tramo registrarFinTramo(Long tramoId) {
        Tramo tramoActual = tramoRepository.findById(tramoId)
                .orElseThrow(() -> new RuntimeException("Tramo no encontrado"));

        if (!"INICIADO".equals(tramoActual.getEstado())) {
            throw new IllegalStateException("Solo se puede finalizar un tramo que ya fue INICIADO.");
        }

        // 1. Finalizar el tramo actual
        tramoActual.setEstado("FINALIZADO");
        tramoActual.setFechaHoraFinReal(LocalDateTime.now());

        Tramo tramoGuardado = tramoRepository.save(tramoActual);

        // 2. BUSCAR Y ACTIVAR EL SIGUIENTE TRAMO (La Reacción en Cadena)
        Integer siguienteSecuencia = tramoActual.getNumeroSecuencia() + 1;

        tramoRepository.findByRutaIdAndNumeroSecuencia(tramoActual.getRutaId(), siguienteSecuencia)
                .ifPresent(siguienteTramo -> {
                    if ("PENDIENTE".equals(siguienteTramo.getEstado())) {
                        siguienteTramo.setEstado("ASIGNADO");
                        // Opcional: Actualizar la fecha estimada de inicio a "AHORA"
                        // siguienteTramo.setFechaHoraInicioEstimada(LocalDateTime.now());
                        tramoRepository.save(siguienteTramo);
                        System.out.println("🔗 Tramo siguiente (ID " + siguienteTramo.getId() + ") activado automáticamente.");
                    }
                });

        return tramoGuardado;
    }

    /**
     * Listar tramos pendientes para un camión (El chofer ve sus viajes).
     */
    public List<Tramo> obtenerTramosPorCamion(String dominio) {
        // Traemos
        return tramoRepository.findByCamionDominioAndEstadoNot(dominio, "FINALIZADO");
    }

    /**
     * Requisito: Observar los contenedores que están en un depósito.
     * Buscamos tramos cuyo origen sea este depósito y aún no hayan salido (Estado ASIGNADO).
     */
    public List<Tramo> obtenerStockEnDeposito(Long depositoId) {
        return tramoRepository.findByOrigenDepositoIdAndEstado(depositoId, "ASIGNADO");
    }

}
