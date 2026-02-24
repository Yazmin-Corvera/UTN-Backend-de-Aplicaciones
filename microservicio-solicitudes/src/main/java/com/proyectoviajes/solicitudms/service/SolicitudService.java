package com.proyectoviajes.solicitudms.service;

import com.proyectoviajes.solicitudms.dto.*;
import com.proyectoviajes.solicitudms.model.Solicitud;
import com.proyectoviajes.solicitudms.model.Tramo;
import com.proyectoviajes.solicitudms.repository.SolicitudRepository;
import com.proyectoviajes.solicitudms.repository.TramoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class SolicitudService {

    private static final Logger logger = LoggerFactory.getLogger(SolicitudService.class);

    private final SolicitudRepository solicitudRepository;
    private final TramoRepository tramoRepository;
    private final RestTemplate internalRestTemplate;

    // Variables inyectadas desde application.yml / docker-compose
    // MS INVENTARIO: http://ms-inventario:8085/contenedores
    @Value("${microservices.inventario.url}")
    private String inventarioServiceUrl;

    // MS USUARIOS: http://ms-usuarios:8082/usuarios
    @Value("${microservices.usuarios.url}")
    private String usuariosServiceUrl;

    // MS VIAJES: http://ms-viajes:8083/rutas
    @Value("${microservices.viajes.url}")
    private String viajesServiceUrl;

    public SolicitudService(SolicitudRepository solicitudRepository, TramoRepository tramoRepository, RestTemplate internalRestTemplate) {
        this.solicitudRepository = solicitudRepository;
        this.tramoRepository = tramoRepository;
        this.internalRestTemplate = internalRestTemplate;
    }

    /**
     * Paso 1: Registrar solicitud en estado BORRADOR.
     */
    @Transactional
    public Solicitud registrarNuevaSolicitud(SolicitudRequest request, String clienteKeycloakId, String token) {

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);

        // 1. Validar Cliente
        ClienteDTO clienteDto = new ClienteDTO();
        clienteDto.setEmail(request.getClienteEmail());
        clienteDto.setNombre(request.getClienteNombre());
        clienteDto.setApellido(request.getClienteApellido());
        clienteDto.setTelefono(request.getClienteTelefono());
        HttpEntity<ClienteDTO> entityUsuario = new HttpEntity<>(clienteDto, headers);

        try {
            // URL Final: http://ms-usuarios:8082/usuarios/validar-o-registrar
            internalRestTemplate.exchange(
                    usuariosServiceUrl + "/validar-o-registrar",
                    HttpMethod.POST,
                    entityUsuario,
                    Object.class
            );
        } catch (Exception e) {
            logger.error("Fallo al llamar MS Usuarios: {}", e.getMessage());
        }

        // 2. Crear Contenedor
        ContenedorDTO contenedorRequest = new ContenedorDTO();
        contenedorRequest.setPesoKg(request.getPesoKg());
        contenedorRequest.setVolumenM3(request.getVolumenM3());
        contenedorRequest.setClienteKeycloakId(clienteKeycloakId);
        contenedorRequest.setEstado("BORRADOR");

        HttpEntity<ContenedorDTO> entityInventario = new HttpEntity<>(contenedorRequest, headers);
        ContenedorDTO contenedorPersistido;

        try {
            // URL Final: http://ms-inventario:8085/contenedores
            contenedorPersistido = internalRestTemplate.exchange(
                    inventarioServiceUrl,
                    HttpMethod.POST,
                    entityInventario,
                    ContenedorDTO.class
            ).getBody();
        } catch (Exception e) {
            logger.error("Fallo al llamar MS Inventario: {}", e.getMessage());
            throw new IllegalStateException("No se pudo crear el contenedor", e);
        }

        if (contenedorPersistido == null || contenedorPersistido.getId() == null) {
            throw new IllegalStateException("Inventario no creó el contenedor correctamente");
        }

        // 3. Estimación de Costos (MS Viajes)
        CalculoEstimadoResponse estimacion = null;
        if (viajesServiceUrl != null) {
            RutaCalculoDTO rutaRequest = new RutaCalculoDTO();
            List<double[]> puntos = new ArrayList<>();
            puntos.add(new double[]{request.getOrigenLatitud(), request.getOrigenLongitud()});
            puntos.add(new double[]{request.getDestinoLatitud(), request.getDestinoLongitud()});
            rutaRequest.setPuntosRuta(puntos);

            // Asegúrate que tu DTO en este microservicio tenga los nombres correctos para serializar a JSON
            // (pesoKg y volumenM3) para que coincida con lo que espera MS-VIAJES
            rutaRequest.setPesoContenedorKg(request.getPesoKg());
            rutaRequest.setVolumenContenedorM3(request.getVolumenM3());

            HttpEntity<RutaCalculoDTO> entityViajes = new HttpEntity<>(rutaRequest, headers);
            try {
                // URL Final: http://ms-viajes:8083/rutas/estimacion
                estimacion = internalRestTemplate.exchange(
                        viajesServiceUrl + "/estimacion",
                        HttpMethod.POST,
                        entityViajes,
                        CalculoEstimadoResponse.class
                ).getBody();
            } catch (Exception e) {
                logger.warn("⚠️ Fallo de conexión MS Viajes: {}", e.getMessage());
                estimacion = new CalculoEstimadoResponse();
                estimacion.setCostoEstimado(0.0);
                estimacion.setTiempoEstimadoHoras(0L);
            }
        }

        // 4. Guardar Solicitud
        Solicitud solicitud = new Solicitud();
        solicitud.setContenedorId(contenedorPersistido.getId());
        solicitud.setClienteKeycloakId(clienteKeycloakId);
        solicitud.setEstado("BORRADOR");
        solicitud.setFechaCreacion(LocalDateTime.now());
        solicitud.setOrigenDireccion(request.getOrigenDireccion());
        solicitud.setOrigenLatitud(request.getOrigenLatitud());
        solicitud.setOrigenLongitud(request.getOrigenLongitud());
        solicitud.setDestinoDireccion(request.getDestinoDireccion());
        solicitud.setDestinoLatitud(request.getDestinoLatitud());
        solicitud.setDestinoLongitud(request.getDestinoLongitud());

        if (estimacion != null) {
            solicitud.setCostoEstimado(estimacion.getCostoEstimado());
            solicitud.setTiempoEstimadoHoras(estimacion.getTiempoEstimadoHoras());
        }

        return solicitudRepository.save(solicitud);
    }

    /**
     * Paso 2: Confirmar solicitud a estado PROGRAMADA.
     */
    @Transactional
    public Solicitud confirmarSolicitud(Long solicitudId, ConfirmacionSolicitudDTO confirmacionDatos, String token) {

        // 1. Buscar solicitud local
        Solicitud solicitud = solicitudRepository.findById(solicitudId)
                .orElseThrow(() -> new RuntimeException("Solicitud no encontrada"));

        if (!"BORRADOR".equals(solicitud.getEstado())) {
            throw new IllegalStateException("Solo se pueden confirmar solicitudes en estado BORRADOR");
        }

        // --- INICIO VALIDACIÓN DE CAPACIDAD (REGLA DE NEGOCIO) ---

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        try {
            // A. Obtener datos del Contenedor (Carga)
            ContenedorDTO contenedor = internalRestTemplate.exchange(
                    inventarioServiceUrl + "/" + solicitud.getContenedorId(),
                    HttpMethod.GET,
                    entity,
                    ContenedorDTO.class
            ).getBody();

            // B. Obtener datos del Camión (Transporte)
            // Ajustamos la URL base si es necesario (quitamos /contenedores y ponemos /camiones)
            String baseUrl = inventarioServiceUrl.replace("/contenedores", "");
            String urlCamion = baseUrl + "/camiones/" + confirmacionDatos.getCamionDominio();

            CamionDTO camion = internalRestTemplate.exchange(
                    urlCamion,
                    HttpMethod.GET,
                    entity,
                    CamionDTO.class
            ).getBody();

            // C. Comparar (Validación)
            if (contenedor != null && camion != null) {
                if (Boolean.FALSE.equals(camion.getDisponible())) {
                    throw new IllegalStateException(String.format(
                            "El camión %s NO está disponible (ya está asignado a otro viaje).",
                            camion.getDominio()));
                }
                if (contenedor.getPesoKg() > camion.getCapacidadPesoKg()) {
                    throw new IllegalArgumentException(String.format(
                            "El camión %s no soporta el peso. Carga: %.2fkg, Capacidad: %.2fkg",
                            camion.getDominio(), contenedor.getPesoKg(), camion.getCapacidadPesoKg()));
                }
                if (contenedor.getVolumenM3() > camion.getCapacidadVolumenM3()) {
                    throw new IllegalArgumentException(String.format(
                            "El camión %s no soporta el volumen. Carga: %.2fm3, Capacidad: %.2fm3",
                            camion.getDominio(), contenedor.getVolumenM3(), camion.getCapacidadVolumenM3()));
                }
                logger.info("✅ Validación de capacidad exitosa para camión {}", camion.getDominio());
            }



        } catch (IllegalArgumentException | IllegalStateException e) {
            //  errores de validación para que lleguen al Controller (400 Bad Request idealmente)
            throw e;
        } catch (Exception e) {
            logger.error("Error validando capacidades en Inventario: {}", e.getMessage());
            throw new RuntimeException("No se pudo validar la capacidad del camión. Intente nuevamente.");
        }
        // --- FIN VALIDACIÓN ---

        // 3. Actualizar datos de la Solicitud
        solicitud.setEstado("PROGRAMADA");
        solicitud.setCostoFinal(confirmacionDatos.getCostoFinal());

        Solicitud guardada = solicitudRepository.save(solicitud);

        // 3. GENERACIÓN DE TRAMOS (Lógica de Desdoblamiento)

        if (confirmacionDatos.getDepositoIntermedioId() != null) {
            // --- LÓGICA DE COSTO DE ESTADÍA ---
            Double costoEstadiaExtra = 0.0;
            try {
                // 1. Consultamos a MS-INVENTARIO cuánto sale el depósito por día
                // URL: http://ms-inventario:8085/depositos/{id}
                String baseUrl = inventarioServiceUrl.replace("/contenedores", ""); // Ajuste de URL base
                String urlDeposito = baseUrl + "/depositos/" + confirmacionDatos.getDepositoIntermedioId();

                HttpHeaders headersEstadia = new HttpHeaders();
                headers.setBearerAuth(token);
                HttpEntity<Void> entityEstadia = new HttpEntity<>(headersEstadia);

                // Usamos Map para no crear un DTO nuevo (clave "costoEstadiaDiario")
                Map<String, Object> depositoInfo = internalRestTemplate.exchange(
                        urlDeposito, HttpMethod.GET, entityEstadia, Map.class
                ).getBody();

                if (depositoInfo != null && depositoInfo.get("costoEstadiaDiario") != null) {
                    Double costoDiario = Double.valueOf(depositoInfo.get("costoEstadiaDiario").toString());
                    int dias = (confirmacionDatos.getDiasEstadia() != null) ? confirmacionDatos.getDiasEstadia() : 0;

                    costoEstadiaExtra = costoDiario * dias;
                    logger.info("💰 Se sumó costo de estadía: ${} ({} días x ${})", costoEstadiaExtra, dias, costoDiario);
                }

            } catch (org.springframework.web.client.HttpClientErrorException e) {
                // Si el microservicio responde 404 Not Found
                logger.error("El depósito no existe: {}", e.getMessage());
                throw new IllegalArgumentException("El Depósito con ID " + confirmacionDatos.getDepositoIntermedioId() + " NO existe.");

            } catch (Exception e) {
                // Otros errores (conexión caída, etc.)
                logger.error("Error validando depósito: {}", e.getMessage());
                throw new RuntimeException("No se pudo validar el depósito intermedio. Verifique el ID.");
            }

            // 2. Actualizamos el Costo Final sumando la estadía
            Double costoTotalConEstadia = confirmacionDatos.getCostoFinal() + costoEstadiaExtra;
            solicitud.setCostoFinal(costoTotalConEstadia);
            // Guardamos de nuevo la solicitud con el precio actualizado
            solicitudRepository.save(solicitud);

            // --- FIN LÓGICA DE COSTO ---
            // CASO A: VIAJE CON ESCALA (2 Tramos)

            // Tramo 1: Origen -> Depósito
            Tramo tramo1 = new Tramo();
            tramo1.setRutaId(solicitud.getId());
            tramo1.setNumeroSecuencia(1);
            tramo1.setTipo("ORIGEN_DEPOSITO");
            tramo1.setCamionDominio(confirmacionDatos.getCamionDominio());
            tramo1.setEstado("ASIGNADO");

            // Dividimos la distancia arbitrariamente para el registro (50% cada uno)
            // O idealmente pediríamos distancias parciales en el DTO. Para TPI, 50/50 es aceptable.
            tramo1.setDistanciaKm(confirmacionDatos.getDistanciaKm() / 2);
            tramo1.setDestinoDepositoId(confirmacionDatos.getDepositoIntermedioId());
            tramo1.setFechaHoraInicioEstimada(LocalDateTime.now().plusHours(1));

            tramoRepository.save(tramo1);

            // Tramo 2: Depósito -> Destino
            Tramo tramo2 = new Tramo();
            tramo2.setRutaId(solicitud.getId());
            tramo2.setNumeroSecuencia(2);
            tramo2.setTipo("DEPOSITO_DESTINO");
            tramo2.setCamionDominio(confirmacionDatos.getCamionDominio()); // Mismo camión o podría cambiar
            tramo2.setEstado("PENDIENTE"); // El segundo tramo espera a que termine el primero

            tramo2.setDistanciaKm(confirmacionDatos.getDistanciaKm() / 2);
            tramo2.setOrigenDepositoId(confirmacionDatos.getDepositoIntermedioId());

            // La fecha estimada del 2do tramo depende de la estadía
            int dias = (confirmacionDatos.getDiasEstadia() != null) ? confirmacionDatos.getDiasEstadia() : 0;
            tramo2.setFechaHoraInicioEstimada(LocalDateTime.now().plusHours(1).plusDays(dias));

            tramoRepository.save(tramo2);

        } else {
            // CASO B: VIAJE DIRECTO (1 Tramo - Lo que ya tenías)
            Tramo nuevoTramo = new Tramo();
            nuevoTramo.setRutaId(solicitud.getId());
            nuevoTramo.setNumeroSecuencia(1);
            nuevoTramo.setTipo("ORIGEN_DESTINO");
            nuevoTramo.setCamionDominio(confirmacionDatos.getCamionDominio());
            nuevoTramo.setEstado("ASIGNADO");
            nuevoTramo.setDistanciaKm(confirmacionDatos.getDistanciaKm());
            nuevoTramo.setCostoAproximado(confirmacionDatos.getCostoFinal());
            nuevoTramo.setFechaHoraInicioEstimada(LocalDateTime.now().plusHours(1));
            tramoRepository.save(nuevoTramo);
        }

        // 5. Sincronización Externa (Actualizar estados)
        try {
            // Actualizar estado Contenedor
            Map<String, String> bodyEstado = Collections.singletonMap("estado", "PROGRAMADA");
            HttpEntity<Map<String, String>> entityEstado = new HttpEntity<>(bodyEstado, headers);

            internalRestTemplate.exchange(
                    inventarioServiceUrl + "/" + solicitud.getContenedorId() + "/estado",
                    HttpMethod.PATCH,
                    entityEstado,
                    Void.class
            );

            // Ocupar Camión
            if (confirmacionDatos.getCamionDominio() != null) {
                String baseUrl = inventarioServiceUrl.replace("/contenedores", "");
                String urlDispo = baseUrl + "/camiones/" + confirmacionDatos.getCamionDominio() + "/disponibilidad";
                HttpEntity<Boolean> entityCamion = new HttpEntity<>(false, headers);

                internalRestTemplate.exchange(urlDispo, HttpMethod.PATCH, entityCamion, Void.class);
            }

        } catch (Exception e) {
            logger.error("Error en sincronización post-confirmación: {}", e.getMessage());
        }

        return guardada;
    }

    public List<Solicitud> obtenerSolicitudesCliente(String clienteKeycloakId) {
        return solicitudRepository.findByClienteKeycloakId(clienteKeycloakId);
    }

    /**
     * Paso Final: Marcar la solicitud como ENTREGADA.
     * CORREGIDO: Ahora recibe el TOKEN para poder liberar recursos.
     */
    @Transactional
    public Solicitud marcarComoEntregada(Long solicitudId, String token) { // Agregado el token
        Solicitud solicitud = solicitudRepository.findById(solicitudId)
                .orElseThrow(() -> new RuntimeException("Solicitud no encontrada"));

        if (!"PROGRAMADA".equals(solicitud.getEstado()) && !"EN_VIAJE".equals(solicitud.getEstado())) {
            // Validación opcional
        }

        solicitud.setEstado("ENTREGADA");

        // Cálculo de Tiempo Real
        java.time.Duration duracion = java.time.Duration.between(solicitud.getFechaCreacion(), LocalDateTime.now());

        // MEJORA: Convertir a Double con decimales (ej: 5.5 horas)
        double horasReales = (double) duracion.toMinutes() / 60.0;
        solicitud.setTiempoRealHoras(horasReales);

        // Actualizar Inventario (Liberar contenedor a ENTREGADO)
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(token); // ✅ Usamos el token recibido
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, String> bodyEstado = Collections.singletonMap("estado", "ENTREGADO");
            HttpEntity<Map<String, String>> entityEstado = new HttpEntity<>(bodyEstado, headers);

            // URL: http://ms-inventario:8085/contenedores/{id}/estado
            internalRestTemplate.exchange(
                    inventarioServiceUrl + "/" + solicitud.getContenedorId() + "/estado",
                    HttpMethod.PATCH,
                    entityEstado,
                    Void.class
            );
            logger.info("Contenedor {} marcado como ENTREGADO en inventario.", solicitud.getContenedorId());

        } catch (Exception e) {
            logger.error("No se pudo liberar el contenedor en inventario: {}", e.getMessage());
        }
        List<Tramo> tramos = tramoRepository.findByRutaId(solicitud.getId());

        if (!tramos.isEmpty()) {
            // Tomamos el camión del primer tramo (asumimos que es el mismo para todo el viaje)
            String dominioCamion = tramos.get(0).getCamionDominio();

            if (dominioCamion != null) {
                try {
                    // Preparamos URL: .../camiones/{dominio}/disponibilidad
                    String baseUrl = inventarioServiceUrl.replace("/contenedores", "");
                    String urlCamion = baseUrl + "/camiones/" + dominioCamion + "/disponibilidad";

                    HttpHeaders headers = new HttpHeaders();
                    headers.setBearerAuth(token);
                    headers.setContentType(MediaType.APPLICATION_JSON);

                    // Enviamos TRUE para liberar
                    HttpEntity<Boolean> entityCamion = new HttpEntity<>(true, headers);

                    internalRestTemplate.exchange(
                            urlCamion,
                            HttpMethod.PATCH,
                            entityCamion,
                            Void.class
                    );
                    logger.info("🚛 Camión {} liberado y listo para otro viaje.", dominioCamion);

                } catch (Exception e) {
                    logger.error("Error al liberar camión: {}", e.getMessage());
                }
            }
        }

        return solicitudRepository.save(solicitud);
    }

    // Dashboard: Listar todas o filtrar por estado
    public List<Solicitud> listarSolicitudes(String estado) {
        if (estado != null && !estado.isEmpty()) {
            return solicitudRepository.findByEstado(estado);
        }
        return solicitudRepository.findAll();
    }
}