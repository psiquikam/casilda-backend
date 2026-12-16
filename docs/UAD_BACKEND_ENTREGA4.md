# Módulo UAD Equipos 3 y 4: backend, Entrega 4 (integración)

**Rama:** `feat/12/023/casilda/uad-integracion`, desde `main` (`53a03f2`).

**Base:** `UAD_INTEGRACION_DECISIONES.md` del 2026-12-15 (decisiones P2 a P5 y T1 a T6) y el diagnóstico `uad-diagnostico-integracion.md`. La forma exacta de cada respuesta está en `UAD_COORD_BACKEND.md`, sección «Contrato publicado».

Todos los cambios de contrato son aditivos, salvo uno: `Reportante.primerNombre` ya no trae el nombre completo (ver 7).

## 1. Roles: ADMIN y coordinación (P2)

| Rol | Lectura | Escritura | `GET /uad/contexto` |
|---|---|---|---|
| `ADMIN` | Todo el módulo, sin filtro de competencia, casos activos y finalizados | Todo, actuando como ambos equipos | `equipos: [EQUIPO_3, EQUIPO_4]`, capacidades de escritura |
| `UAD_COORDINACION` | Todo el módulo, sin filtro de competencia, casos activos y finalizados | Nada: 403 `SIN_PERMISO` | `equipos: []`, `coordinacion: true`, `VER_NDI, VER_NDA, VER_CASOS, LECTURA_GLOBAL` |
| `UAD_EQUIPO_3/4` | Según competencia (sin cambios) | Según competencia (sin cambios) | Sin cambios |

- `UadUsuarioActual` decide: `conEquipo()` para escribir (coordinación: 403 `SIN_PERMISO`), `paraLectura()` para leer.
- La coordinación ve en `accionesDisponibles` solo `DESCARGAR_EVIDENCIAS` y `CONSULTAR_CASOS_ASOCIADOS`. La consulta de casos asociados se trata como lectura: no vincula y queda auditada. El catálogo de actuaciones le llega con todo `ejecutable: false`.
- ADMIN firma los eventos con el equipo responsable del caso o, en la noticia, con el equipo instructor (o sin equipo si la vinculación no está determinada).
- `GET /uad/casos` acepta `estadoGestion` (`ACTIVA` por defecto, `FINALIZADA`, `TODAS`). Solo tiene efecto con lectura global. Los equipos siguen viendo su bandeja activa.

**Pendiente de ratificación jurídica:** el catálogo de roles (§1 y §3) dice que la jerarquía no da acceso irrestricto a expedientes reservados. P2 lo amplía por decisión expresa del 2026-12-15 (D-UAD-03).

## 2. Errores (T3, T4)

- En los controladores UAD (`controller.uad`), todo 400 lleva `codigo: VALIDACION`: `@Valid`, tipo de parámetro inválido (antes 500), parámetro obligatorio ausente y JSON ilegible (`UadExceptionHandler`).
- Los IDs de ruta mal formados (`noticiaId`, `casoUadId`, `evidenciaId`) siguen dando 404 `NO_ENCONTRADO`. `solicitudId` de «Mis reportes» es UUID tipado y ahora da 400 `VALIDACION`.
- **Cambio transversal (fuera de UAD):** `JwtAuthenticationFilter` ignora un `Authorization` inválido o vencido cuando la ruta es `publico = true` en la tabla `endpoint` **y empieza por `/uad/`** (hoy solo `POST /uad/noticias-anonimas`), y sigue sin sesión. Para saber si la ruta es pública reutiliza `DynamicEndpointAuthorizationManager.esRutaPublica`, con la misma lógica de coincidencia que la autorización.
- Por qué solo `/uad/`: otras rutas públicas tienen pruebas que exigen 401 con token inválido a propósito. `POST /reportes` (`ReporteCasoIntegrationTest.tokenInvalidoNoSeConvierteEnReporteAnonimo`) evita que una sesión vencida termine en un reporte anónimo sin dueño, y los maestros públicos (`MaestroAuthorizationIntegrationTest`) también lo esperan. Aplicar T3 a todas las rutas públicas cambiaría ese comportamiento; queda como pregunta.

## 3. Límite de envíos de la queja anónima (T1, T2)

- `POST /uad/noticias-anonimas`: más de 3 envíos en 10 minutos o más de 10 en 24 horas desde el mismo origen responde 429 `DEMASIADOS_ENVIOS` con `Retry-After` (segundos).
- Un cuerpo inválido (400) no consume cupo. Un envío rechazado tampoco.
- **Anonimato:** la IP (de `IpCliente`, que lee `X-Forwarded-For`) solo se usa en memoria como HMAC-SHA256 con una sal aleatoria generada al arrancar, que no se guarda. No se escribe en tablas ni en logs. Las claves expiran con la ventana y la memoria está acotada (se descartan las de uso más antiguo).
- `IpCliente` pasa a ser público para usarlo desde `controller.uad` (cambio mínimo, sin cambio de lógica).
- Con varias instancias, cada una cuenta por separado.

Propiedades opcionales (con valores por defecto en el código, no se tocó `application.yml`):

- `uad.nda.limite.habilitado`
- `uad.nda.limite.corta.maximo`
- `uad.nda.limite.corta.ventana`
- `uad.nda.limite.larga.maximo`
- `uad.nda.limite.larga.ventana`
- `uad.nda.limite.max-claves`

**Para DevOps:**

- El proxy debe **sobrescribir** `X-Forwarded-For` con la IP real y no aceptar la del cliente. Si la reenvía tal cual, quien envíe una cabecera falsa en cada petición elude el límite.
- Excluir o truncar la IP en los logs de acceso del proxy para esta ruta (D-UAD-02).

## 4. Decisiones estructuradas (P3)

- `uad_noticia` guarda la última decisión de la evaluación en columnas propias (`decision_*`). `NoticiaDetalle.decision` la devuelve con los nombres de catálogo resueltos.
- `uad_caso` guarda la remisión por competencia (`remision_*`). `CasoUadDetalle.remision` la devuelve.
- Las decisiones anteriores a esta entrega devuelven `null`: su dato sigue en el historial como texto. No se hizo migración de datos.
- La descarga de evidencias deja un evento `EVIDENCIA_DESCARGADA` en el historial de la noticia y, si existe, del caso. El valor de enum es nuevo para el frontend.

## 5. Remisión a la Ruta (P5)

`POST /uad/casos/{casoUadId}/remisiones-ruta`, cuerpo `{actorDestino, motivo, version}`, respuesta `ResultadoAccionCaso`.

- La gestión UAD sigue `ACTIVA`, sin cambio de fase ni de equipo. Se conserva el `casoId`. Sube la `version`.
- Registro en la tabla nueva `uad_remision_ruta`. Evento `REMISION_RUTA`. Notificación `REMISION_INTERNA` a `ACTOR_DESTINO` en `PENDIENTE`.
- `REMISION_RUTA` pasa a ejecutable en el catálogo de actuaciones.
- `CasoUadDetalle.remisionesRuta[]` lista las remisiones del caso.

**Decisión: no se crea nada en el módulo del actor destino.** Revisé los mecanismos existentes:

- `DerivacionInternaAlma` (Línea Alma) cuelga de una atención APH, un caso de psicología o un `Caso` del Equipo de Atención, con consentimiento y destino propios. Un caso UAD no es ninguno de esos y su `casoId` puede no existir como `Caso`.
- Las NDI que llegan a la UAD desde otros actores usan `ReporteCaso` y la ruta de activación. No hay un equivalente para que la UAD envíe a otro actor.
- Las solicitudes de Seguridad de Personas y Bienes tienen su propio flujo de radicación.

Crear algo en esos módulos obliga a cambiar su modelo y sus bandejas, fuera del alcance de esta rama. La remisión queda registrada con `estado_recepcion = PENDIENTE_RECEPCION`. Cuando cada actor tenga bandeja de remisiones de la UAD, la leerá de `uad_remision_ruta`.

## 6. Solicitud de información (T5)

`SOLICITAR_INFORMACION` solo está disponible si el reporte tiene usuario con cuenta (`ReporteCaso.usuario`). Si no, sale en `motivosNoDisponible`, y si se envía igual responde 400 `VALIDACION`.

## 7. Reportante (contrato §7)

`Reportante.nombreCompleto` trae el nombre de la cuenta. `primerNombre`, `segundoNombre`, `primerApellido` y `segundoApellido` se mantienen en la forma y van en `null`: el origen solo tiene un nombre. Antes el nombre completo iba en `primerNombre`.

## Rutas

| Ruta | Cambio | Roles |
|---|---|---|
| `POST /uad/casos/*/remisiones-ruta` | Nueva | UAD_EQUIPO_3, UAD_EQUIPO_4, ADMIN |
| Todas las rutas UAD de gestión (21) | Nuevo permiso | ADMIN |
| GET de bandejas, casos, evidencias y maestros UAD (14) | Nuevo permiso | UAD_COORDINACION |
| `GET /uad/casos` | Nuevo parámetro `estadoGestion` | Sin cambio de permisos |

## Esquema

Lo crea Hibernate (`ddl-auto: update`). Todo es nullable o tabla nueva:

- `uad_noticia`: `decision_tipo`, `decision_fecha`, `decision_profesional`, `decision_equipo`, `decision_observaciones`, `decision_causal_codigo`, `decision_entidad_codigo`, `decision_fecha_remision`, `decision_justificacion`.
- `uad_caso`: `remision_entidad_codigo`, `remision_fecha_remision`, `remision_justificacion`, `remision_fecha_registro`, `remision_profesional`, `remision_equipo`.
- `uad_remision_ruta` (nueva).

El DDL equivalente está en `database/uad_modulo_entrega4.sql`, sección 1, como documentación. Es idempotente (`ADD COLUMN IF NOT EXISTS`, `CREATE TABLE IF NOT EXISTS`).

## Despliegue

1. Respaldo de la base de datos.
2. Desplegar el WAR (Hibernate crea las columnas y la tabla).
3. Ejecutar, si no están ya, `uad_modulo_entrega1.sql`, `entrega2.sql` y `entrega3.sql`, en ese orden.
4. Ejecutar `database/uad_modulo_entrega4.sql`.
5. Asignar roles en `usuariorol` (`UAD_EQUIPO_3`, `UAD_EQUIPO_4`, `UAD_COORDINACION`).
6. Desplegar el frontend después del backend, nunca antes. En producción el frontend usa los servicios reales (adaptadores `http`, sin mocks). Las bandejas (`uadBandejas`) siguen visibles como hoy; la queja anónima (`uadQuejaAnonima`) y «Mis reportes disciplinarios» (`uadMisReportes`) siguen apagadas y se encienden cuando cada flujo se pruebe de punta a punta en QA. Si el frontend sale primero, ADMIN y coordinación reciben 403 en las bandejas y la remisión a la Ruta da 404.

**Rollback:** volver al WAR anterior deja las columnas y la tabla nuevas sin uso (inocuas) y la ruta `remisiones-ruta` registrada sin controlador (404). Los permisos de ADMIN y coordinación quedan en `endpointrole`, pero el código anterior no les da equipo: ADMIN y coordinación recibirían 403 `SIN_EQUIPO_UAD` en las bandejas. Para retirarlos, borrar las filas de `endpointrole` de esos dos roles sobre rutas `/uad/%` salvo `/uad/contexto`.

## Pruebas

- Unitarias (sin Docker): `UadUsuarioActualTest`, `UadLimiteEnviosNdaTest`, `JwtAuthenticationFilterTest`, más casos nuevos en `UadNoticiaServiceTest`, `UadCasoServiceTest`, `UadControllersTest` y `DynamicEndpointAuthorizationManagerTest`.
- Integración (Testcontainers, `UadIntegrationTest`):
  - flujo solicitar información → responder en «Mis reportes» → la UAD ve la respuesta y el estado `SUBSANACION_RECIBIDA`;
  - ADMIN y coordinación (lectura global, 403 en escritura, `estadoGestion`), remisión a la Ruta;
  - límite de la NDA y token inválido en ruta pública;
  - reporte sin cuenta sin `SOLICITAR_INFORMACION`.
- La semilla `uad-integration-seed.sql` replica los permisos de esta entrega.

Comando sin integración: `mvn test -Dtest='!co.edu.udea.casilda.integration.**' -Dsurefire.failIfNoSpecifiedTests=false`.

## Fuera de esta entrega

- Recepción de la remisión a la Ruta en cada actor destino.
- Límite de envíos compartido entre instancias (necesitaría un almacén común).
- Migración de decisiones anteriores a columnas estructuradas.
