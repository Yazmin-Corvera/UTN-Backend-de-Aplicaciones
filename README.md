# 🚛 Sistema de Logística de Transporte de Contenedores

Trabajo Práctico Integrador - Backend de Aplicaciones 2025  
Carrera: Ingeniería en Sistemas de la Información  

## 📌 Descripción

Sistema backend basado en arquitectura de microservicios para la gestión logística de transporte terrestre de contenedores.

La solución permite registrar solicitudes de traslado, gestionar rutas y tramos, asignar camiones, calcular costos estimados y reales, y realizar seguimiento del estado del envío.

---

## 🧱 Arquitectura

- Arquitectura de Microservicios
- API Gateway
- Servicios independientes desplegados con Docker
- Comunicación REST
- Seguridad con Keycloak y JWT

---

## 🛠 Tecnologías utilizadas

- Java
- Spring Boot
- Spring Security
- Keycloak
- Docker & Docker Compose
- Swagger / OpenAPI
- Base de datos relacional (SQL Server)

---

## 👥 Roles implementados

- Cliente
- Operador / Administrador
- Transportista

---

## 📌 Funcionalidades principales

- Registro de solicitudes de transporte
- Gestión de contenedores, depósitos y camiones
- Asignación de rutas y tramos
- Cálculo de costos estimados y reales
- Validación de capacidad de camiones
- Seguimiento del estado del contenedor
- Autenticación y autorización basada en roles

---

## 🔐 Seguridad

- Autenticación mediante Keycloak
- Validación de token JWT en cada microservicio
- Restricción de endpoints por rol

---

## 🧮 Reglas de negocio implementadas

- Validación de peso y volumen del camión
- Cálculo de tarifa estimada y final
- Cálculo de costos de combustible y estadía
- Registro de fechas reales de inicio y fin de tramo

---

## 🚀 Despliegue

El sistema se ejecuta mediante Docker Compose levantando:

- Microservicios
- API Gateway
- Base de datos
- Keycloak

---

## 👩‍💻 Autora

Yazmín Corvera  
Estudiante de Ingeniería en Sistemas
