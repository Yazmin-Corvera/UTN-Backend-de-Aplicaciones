package com.proyectoviajes.solicitudms.dto;

import lombok.Data;

@Data
public class CamionDTO {
    private String dominio;
    private Double capacidadPesoKg;
    private Double capacidadVolumenM3;
    private Boolean disponible;
}
