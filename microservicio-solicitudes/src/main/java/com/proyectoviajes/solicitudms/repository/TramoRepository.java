package com.proyectoviajes.solicitudms.repository;

import com.proyectoviajes.solicitudms.model.Tramo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TramoRepository extends JpaRepository<Tramo, Long> {

    /**
     * Busca los tramos asignados a un camión específico que no estén finalizados.
     * Útil para que el chofer vea su "lista de tareas".
     */
    List<Tramo> findByCamionDominioAndEstadoNot(String camionDominio, String estado);

    // Opcional: Buscar por ID de ruta si quisieras ver todos los tramos de un viaje
    List<Tramo> findByRutaIdOrderByNumeroSecuenciaAsc(Long rutaId);

    List<Tramo> findByOrigenDepositoIdAndEstado(Long origenDepositoId, String estado);

    // Buscar un tramo específico por ruta y secuencia (ej: Ruta 10002, Tramo 2)
    java.util.Optional<Tramo> findByRutaIdAndNumeroSecuencia(Long rutaId, Integer numeroSecuencia);

    // Buscar todos los tramos de una solicitud
    List<Tramo> findByRutaId(Long rutaId);
}