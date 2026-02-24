package com.proyectoviajes.solicitudms.dto;

import lombok.Data;

@Data
public class ConfirmacionSolicitudDTO {
    // Datos finales calculados
    private Double costoFinal;
    private Double distanciaKm;
    private Double tiempoEstimadoHoras; // Puede ser Double para precisión (7.23 horas)

    // Recurso asignado por el Operador
    private String camionDominio; // La patente del camión elegido (ej: "AA111AA")
    private Long depositoIntermedioId; // id del depósito donde para
    private Integer diasEstadia;       // Cuántos días se queda (para calcular costo)
}