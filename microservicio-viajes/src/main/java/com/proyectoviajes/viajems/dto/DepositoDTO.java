package com.proyectoviajes.viajems.dto;

import lombok.Data;

@Data
public class DepositoDTO {
    private Long id;
    private String nombre;
    private String direccion;
    private Double latitud;
    private Double longitud;
}
