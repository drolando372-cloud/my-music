# CUARTEL V3 — M2 Entrenador de sesión

## Alcance de esta entrega candidata

- Preparación confirmada antes de cada serie.
- Tempo guiado 2-1-2: fase excéntrica (bajada), pausa y fase concéntrica (subida).
- La app no detecta movimiento: cada ciclo temporal requiere confirmación manual para contar la repetición.
- El usuario puede repetir un ciclo o terminar la serie antes del objetivo.
- Al terminar cada serie registra repeticiones confirmadas, calidad técnica, RIR y dolor.
- Descanso cronometrado entre series; se puede confirmar recuperación antes de que termine el reloj.
- Límite de sesión de 75 minutos.
- El motor solo propone progresión si todas las series alcanzan el objetivo, se marcan limpias y se informa RIR 3 o más.
- Dolor marca revisión y detiene la sesión.
- La progresión queda pendiente; M2 no modifica automáticamente series, repeticiones, tempo o dificultad. M3 deberá consumir la sugerencia con criterios de recuperación y rendimiento longitudinal.

## Modelo de datos

`SetPerformance` registra:
- repeticiones previstas;
- repeticiones confirmadas;
- calidad (`CLEAN`, `COMPENSATION`, `INVALID`);
- RIR opcional;
- indicador de dolor.

`SessionEngine` devuelve:
- `READY_TO_PROGRESS`: todas las series cumplen los criterios estrictos;
- `HOLD`: faltan datos o alguna serie no cumple;
- `REVIEW`: se registró dolor.

## Límites conocidos

- El tempo es guiado por temporizador, no medido por cámara ni sensores.
- La calidad técnica es autoinformada; no es una evaluación biomecánica.
- No se aplica progresión automática.
- El límite de 75 minutos detiene la sesión, pero no persiste un estado de reanudación de una serie interrumpida.
- Android/Compose y persistencia deben validarse en GitHub Actions y dispositivo físico.

## Prueba manual

Consultar `PRUEBA_USUARIO_M1.md`, sección “Validación M2 — sesión guiada”.
