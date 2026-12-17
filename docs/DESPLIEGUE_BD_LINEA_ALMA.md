# Despliegue de base de datos de Línea Alma

Procedimiento único para dejar operativas todas las rutas `/alma/*` (APH y Psicología) en una base
nueva o en una que ya tenga versiones anteriores del módulo. Reemplaza la reconstrucción del orden a
partir del README y de las cabeceras de cada script.

No hay herramienta de migraciones: los scripts se ejecutan a mano con `psql`, en el orden de la lista.
Todos son idempotentes, así que la lista completa se puede repetir sobre la misma base.

La prueba `SecuenciaDespliegueLineaAlmaIntegrationTest` corre esta misma lista, en este orden y dos
veces, sobre el esquema que crea Hibernate. Si se agrega, quita o reordena un script, hay que cambiarlo
aquí y en la constante `SECUENCIA` de esa prueba.

## Antes de empezar

1. Respaldar la base (`pg_dump`) y el directorio de evidencias.
2. Tener creados los roles base (`ADMIN`, `COORDINADOR`, `PROFESIONAL`, `REVISOR`, `USUARIO`). En una
   base nueva los crea el paso 1 de la lista.
3. Si el ambiente usa UAD o SPyB, ejecutar primero sus scripts (`uad_modulo_entrega1.sql`,
   `update_spyb_*.sql`). Si esos roles se crean después, repetir los pasos 3, 15 y 16.
4. Arrancar una vez la versión nueva del backend con `SPRING_JPA_HIBERNATE_DDL_AUTO=update` y sin
   tráfico de usuarios. Hibernate crea o completa las tablas mapeadas. Algunas tablas de Línea Alma
   solo las crea Hibernate, no un script: `atencionalmaaph`, `eventoatencionalma`, `catalogoalmaitem`,
   `derivacioninternaalma`, `rutaexternaalma`, `contencionpostcierre` y `evidenciaatencionalma`.
5. Detener el tráfico (o el backend) mientras corre la lista. Hasta terminar el paso 15, los permisos
   de `/alma/*` son los de versiones anteriores.

Cada script se ejecuta así, desde la carpeta `database/`:

```bash
psql "$CADENA_DE_CONEXION" -v ON_ERROR_STOP=1 -1 -f <script>.sql
```

`-1` envuelve el script en una transacción. Los scripts que ya traen `BEGIN`/`COMMIT` se ejecutan
igual, sin `-1`. Si un script falla, no seguir con el siguiente.
Los pasos 15 a 17 ajustan la secuencia de endpoints sin reducir los valores reservados. Mantener
detenidas las escrituras concurrentes durante su ejecución: los cambios de secuencia no se revierten
con la transacción.

## Lista de scripts, en orden

| # | Script | Qué hace | Requiere |
|---|--------|----------|----------|
| 1 | `initial_data.sql` | Roles base, rutas y permisos iniciales. Crea `ALMA_APH` (o renombra `TECNICO_APH`) | Tablas creadas por Hibernate |
| 2 | `update_tipos_identificacion.sql` | Tipos de identificación que usa Línea Alma | Paso 1 |
| 3 | `migration_alma_aph.sql` | Esquema y permisos de APH: columnas de `atencionalmaaph`, intentos, auditoría, límites de consulta, rol `ALMA_COORDINACION` | Paso 1 y arranque previo del backend |
| 4 | `migration_primer_contacto_psicologia.sql` | Casos de Psicología, primer contacto, recontactos y sus permisos | Paso 3 |
| 5 | `update_seguimientos_remisiones_alma.sql` | Novedades y cierre de derivaciones internas y rutas externas | Paso 3 |
| 6 | `update_cierre_observaciones_remisiones_alma.sql` | Columnas de cierre y observaciones de las remisiones | Paso 5 |
| 7 | `update_remisiones_psicologia_casos_alma.sql` | Remisiones sobre casos de Psicología | Pasos 4 y 5 |
| 8 | `update_evidencias_atencion_alma.sql` | Rutas de evidencias de la atención APH | Tabla `evidenciaatencionalma` creada por Hibernate |
| 9 | `update_evidencias_multiples_alma.sql` | Quita la unicidad por atención: varios archivos por atención | Paso 8 |
| 10 | `insert_catalogos_aph.sql` | Catálogos de APH | Tabla `catalogoalmaitem` |
| 11 | `hotfix_catalogos_linea_alma.sql` | Catálogos compartidos según la revisión de flujos. Ver la nota | Paso 10 |
| 12 | `update_rutas_linea_123_alma.sql` | Variantes de Línea 123 en rutas externas | Pasos 10 y 11 |
| 13 | `update_contrato_front_linea_alma.sql` | Alinea códigos de catálogos con el frontend | Pasos 10 a 12 |
| 14 | `insert_catalogos_primer_contacto_psicologia.sql` | Catálogos del primer contacto (provisionales) | Paso 4 |
| 15 | `update_roles_catalogo_linea_alma.sql` | Roles `ALMA_APH`, `ALMA_PSICOLOGIA`, `ALMA_COORDINACION`, `EA_COORDINACION` y matriz de permisos vigente de `/alma/*`. Si crea `EA_COORDINACION`, también le da `POST /alma/remisiones-aph`: los pasos 1 y 3 solo conceden esa ruta a los roles que ya existen cuando corren | Todos los pasos anteriores que tocan permisos (1, 3, 4, 5, 7, 8) |
| 16 | `update_ciclo_caso_psicologia.sql` | Seguimientos, cierre, PDF y agenda del caso; catálogo `motivos-cierre-psicologia` (provisional) y sus permisos | Pasos 4 y 15 |
| 17 | `update_fase3_formulario_violeta.sql` | Fase 3: columnas `grupo` y `padre` de los catálogos, origen de las remisiones (`perfilorigen`, autor, `numerocontrol`, `entidadotra`), `registro` de los seguimientos, tabla `diagnosticoalma`, presunto agresor a cuatro campos, catálogos de la caracterización ampliada, violencias y evaluación (provisionales) y permisos de las rutas nuevas | Pasos 4, 5, 15 y 16 |
| 18 | `update_permisos_derivaciones_recibidas_ea.sql` | Permiso de `GET /alma/derivaciones/internas/recibidas` (`ADMIN` y `EA_COORDINACION`) | Paso 15 |

Notas:

- **Paso 17.** Los catálogos que carga salen del mock del frontend y son provisionales hasta que
  Línea Alma responda P-09. Los códigos de `unidades-academicas` y `programas` son de demostración.
  La tabla `diagnosticoalma` queda con ocho diagnósticos de prueba: el catálogo CIE-10 oficial se
  carga aparte, con `INSERT INTO diagnosticoalma (codigo, nombre, activo) ... ON CONFLICT (codigo) DO UPDATE`
  desde el archivo que entregue la Universidad (código sin punto, como `F411`). El script parte en
  cuatro campos el nombre del presunto agresor ya guardado; repetirlo no cambia nada.
- **Paso 11.** El hotfix reemplaza catálogos compartidos con otros módulos (sexo, orientación sexual,
  identidad de género, campus, régimen y EPS). En QA ya está aplicado. En una base nueva se ejecuta en
  una ventana de mantenimiento. La prueba de la secuencia no lo incluye; tiene la suya
  (`CatalogosAlmaHotfixEsquemaRealIntegrationTest`).
- **Paso 15 va siempre después de cualquier script de permisos.** Los scripts anteriores todavía dan
  permisos a `PROFESIONAL` y `COORDINADOR`; el paso 15 los retira de `/alma/*` y deja la matriz
  vigente. Si más adelante se vuelve a ejecutar alguno de los pasos 1, 3, 4, 5, 7 u 8, hay que repetir
  los pasos 15 y 16.
- **Scripts granulares.** Los `update_permisos_*_aph.sql`, `update_add_rol_*.sql`,
  `update_consulta_previa_aph.sql`, `update_historial_auditoria_aph.sql` y similares son fixtures de
  las pruebas. No forman parte del despliegue: su contenido ya está en los pasos 3 y 15.
- **Pasos 9 y 16** modifican tablas que crea Hibernate. Por eso el backend debe haber arrancado una
  vez antes de la lista (punto 4 de «Antes de empezar»).

## Después de la lista

1. **Asignar roles a las personas.** Ningún script de la lista asigna usuarios. Quien era
   `TECNICO_APH` conserva su asignación como `ALMA_APH`. Las psicólogas que operaban con `PROFESIONAL`
   necesitan además `ALMA_PSICOLOGIA`; quien coordina Línea Alma necesita `ALMA_COORDINACION` (solo
   lectura) y quien audita, `REVISOR` (solo lectura, con acceso a la auditoría). Sin ese paso,
   `PROFESIONAL` y `COORDINADOR` reciben 403 en todo `/alma/*`. Hay dos formas de hacerlo:
   - **Desde la aplicación.** Un `ADMIN` asigna estos roles en la gestión de usuarios (alta y
     edición). No hay lista blanca de roles: la pantalla ofrece todos los de `GET /maestros/roles` y
     una persona puede tener varios.
   - **Carga inicial por lista de correos.** `plantilla_asignacion_roles_linea_alma.sql` es una
     plantilla sin datos reales. Se copia fuera del repositorio, se reemplaza el bloque «LISTA» y se
     ejecuta con `psql -1 -v ON_ERROR_STOP=1 -f` después del paso 15. Solo agrega asignaciones de
     `ALMA_APH`, `ALMA_PSICOLOGIA`, `ALMA_COORDINACION` y `REVISOR`; no crea usuarios ni quita roles.
     Se detiene sin cambiar nada si un correo no existe, si el usuario está inactivo o si quedan
     correos de ejemplo. Se puede repetir con la misma lista. La copia con correos reales no se sube
     al repositorio.
2. **Texto de consentimiento.** Debe existir un texto activo en el catálogo `textos-consentimiento`.
   El texto oficial está pendiente de revisión jurídica y no lo carga ningún script de esta lista.
   Solo para QA existe `qa_borrador_texto_consentimiento_alma.sql`, marcado «BORRADOR QA, sin validez».
   No se ejecuta en producción.
3. **Variables de entorno** (plantillas en `deploy/`):

   | Variable | Valor | Para qué |
   |----------|-------|----------|
   | `APP_ALMA_CONSULTA_PREVIA_HABILITADA` | `true` (por defecto) | Consulta previa de personas. `false` la apaga y la ruta responde 404. La auditoría no depende de esta variable |
   | `APP_ALMA_PSICOLOGIA_MAX_INTENTOS` | `5` (por defecto) | Intentos de contacto antes del cierre por no contacto |
   | `APP_ALMA_FASE3_CONTACTO_EFECTIVO` | `false` (por defecto) | Exige iniciar la atención antes del primer contacto y de las remisiones de Psicología. Se enciende junto con la bandera `contactoEfectivo` del frontend |
   | `APP_ALMA_FASE3_CONTROLES_VIOLETA` | `false` (por defecto) | Rechaza con 409 una remisión al mismo destino que otra abierta. Se enciende junto con `controlesVioleta` |
   | `APP_ALMA_FASE3_SEGUIMIENTOS_EN_BANDEJA` | `false` (por defecto) | Suma los controles programados a la bandeja de Psicología y admite el filtro `tipo`. Se enciende junto con `seguimientosEnBandeja` |
   | `APP_REPORTES_EVIDENCIAS_DIRECTORIO` | Ruta absoluta, persistente y privada | Evidencias de reportes y de atenciones APH. Debe quedar en el respaldo |
   | `APP_CORS_ALLOWED_ORIGINS` | Orígenes del frontend, separados por coma | Sin `*` ni `localhost` en producción |
   | `LOGGING_LEVEL_ORG_HIBERNATE_SQL`, `LOGGING_LEVEL_ORG_HIBERNATE_ORM_JDBC_BIND` | `WARN` | Las sentencias SQL y sus parámetros no van al log en producción |

   `application.yml` trae `show-sql: true` y el nivel `DEBUG` para desarrollo. En producción y QA los
   apagan las variables de las plantillas; no desplegar sin ellas.
4. **Límites de carga.** Cada evidencia de APH pesa máximo 10 MB y el total por atención 25 MB. El
   proxy (Apache) y el conector de Tomcat deben aceptar al menos 26 MB por petición; si el proxy corta
   antes, el cliente recibe un 413 en HTML y no el JSON de la API.
5. Reiniciar el backend y comprobar con un usuario de cada rol: bandeja APH, bandeja de Psicología,
   detalle de un caso y agenda.

## Verificación rápida en la base

```sql
-- Roles de Línea Alma
SELECT codigo, nombre, activo FROM rol
WHERE codigo IN ('ALMA_APH', 'ALMA_PSICOLOGIA', 'ALMA_COORDINACION', 'EA_COORDINACION', 'TECNICO_APH');
-- TECNICO_APH no debe aparecer.

-- Ningún rol genérico en /alma/*, salvo la remisión a APH desde otros módulos
SELECT e.path, e.http_method, r.codigo FROM endpointrole er
JOIN endpoint e ON e.id = er.idendpoint JOIN rol r ON r.id = er.idrol
WHERE e.path LIKE '/alma/%' AND e.path <> '/alma/remisiones-aph'
  AND r.codigo IN ('PROFESIONAL', 'COORDINADOR');
-- Debe devolver cero filas.
```
