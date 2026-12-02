-- Estados requeridos para registrar si una cita fue atendida o hubo inasistencia.
-- Idempotente para poder ejecutarse sobre QA y al reconstruir una base local.
-- Antes de aplicarlo, verificar que las citas existentes usen estos IDs con el mismo significado.
INSERT INTO estadocita (id, nombre) VALUES
    (1, 'Programada'),
    (2, 'Cancelada'),
    (3, 'Reprogramada'),
    (4, 'Atendida'),
    (5, 'Inasistencia')
ON CONFLICT (id) DO UPDATE SET nombre = EXCLUDED.nombre;
