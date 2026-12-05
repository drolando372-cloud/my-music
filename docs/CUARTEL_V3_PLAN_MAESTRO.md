# CUARTEL — Plan maestro V3

**Base:** Cuartel V2 (Kotlin + Jetpack Compose, offline).  
**Principio rector:** ciencia del ejercicio + presupuesto real + adherencia sostenible.  
**Estética:** programa de defensa civil / consola nuclear retro; agresiva y humorística, pero nunca humillante ni médicamente irresponsable.

## Diagnóstico de V2

1. La clasificación Recluta/Guerrero/Comando se deriva de tres cifras (flexiones, sentadillas y plancha) con umbrales arbitrarios y suma puntos entre capacidades no equivalentes.
2. Las pruebas se solicitan en un solo formulario; no hay protocolo paso a paso, control del tempo, demostración secuencial ni cronómetro integrado para plancha.
3. El motor de progresión aplica una escalera fija (repeticiones → series → tempo → menos descanso → nivel), sin considerar patrón, calidad, dolor, RIR, recuperación ni historial.
4. El entrenamiento inicial de 3×8 no está individualizado. El calendario por nivel eleva días sin demostrar capacidad de recuperación.
5. La rutina “Tirón” contiene press militar, patrón de empuje.
6. La ejecución marca una serie como completada sin registrar repeticiones realmente hechas, tempo observado, rango, calidad ni esfuerzo; el RIR se pregunta con categorías muy gruesas.
7. La animación actual es una figura 2D genérica en bucle. No sincroniza fases de repetición ni pausa con el usuario.
8. El diario de comida suma porciones, pero las metas calóricas y de actividad son demasiado simplificadas; no hay control suficiente de comida por momento del día, presupuesto ni incertidumbre de porciones.
9. El historial de sesiones, fatiga, dolor, descanso y reprogramación es insuficiente para progresar con seguridad.

## Reglas no negociables

- No llamar “Comando” a una persona por superar tres pruebas breves. Los rangos son operativos, explicables y específicos por patrón de movimiento.
- No evaluar con pruebas máximas al principiante. Las pruebas iniciales serán submáximas, con técnica estandarizada y parada ante dolor, mareo o pérdida de forma.
- La técnica precede al volumen. El sistema nunca recompensa repeticiones defectuosas.
- El fallo muscular no es requisito. El esfuerzo se guía con RIR/RPE, normalmente dejando 2–3 repeticiones en reserva al principio.
- Tempo controlado para enseñar y estandarizar; no afirmar que una cadencia lenta concreta sea universalmente superior.
- No prescribir 5 días solo porque el usuario recibió una etiqueta alta. La frecuencia depende del historial, disponibilidad y recuperación.
- Nutrición económica con alimentos comunes y sustituciones por costo. No exigir suplementos ni alimentos caros.
- Cámara: estimación aproximada y opcional, con consentimiento, procesamiento local preferente y advertencia explícita de que no sustituye supervisión profesional. No diagnosticar ni certificar técnica.
- Persistencia y compatibilidad: conservar los datos V2; toda migración o cambio de almacenamiento requiere respaldo y pruebas.

## Arquitectura y módulos V3

### M0 — Auditoría y especificación (completado en esta entrega)
- Inspección de fuente y APK V2.
- Registro de defectos, decisiones, evidencia y plan modular.
- Sin tocar datos del usuario ni declarar V2 certificada.

### M1 — Perfil, seguridad y evaluación inicial (candidato Alpha 2; compilación Android pendiente)
- Perfil ampliado: edad, peso, altura, objetivo, experiencia real, días disponibles, tiempo por sesión, equipo, limitaciones/dolor y presupuesto alimentario.
- Pruebas individuales, una por pantalla y con instrucciones, animación/diagrama, errores comunes, criterio de parada y temporizador cuando corresponda.
- Evaluación por patrón: empuje horizontal/vertical, sentadilla, bisagra de cadera, tracción y estabilidad del tronco.
- Resultado como decisión por movimiento (bajar dificultad, mantener, probar un escalón superior o revisión) + confianza de la medición; sin título global engañoso.
- Repetición de evaluación con intervalo y condiciones comparables.

### M2 — Biblioteca técnica y entrenador de sesión (candidato Alpha 3; compilación Android pendiente)
- Catálogo con regresiones/progresiones, equipo alternativo, rango, respiración, errores y contraindicaciones prácticas.
- Máquina de estados: preparación → demostración → listo → fase excéntrica → pausa → concéntrica → pausa → descanso → confirmación de esfuerzo → siguiente serie.
- Metrónomo/guía visual sincronizada, tempo configurable y cronómetro real por ejercicio/serie/descanso.
- El usuario confirma repeticiones válidas; no simular detección automática.
- Pausa, omisión y salida segura; recuperación del estado si la app se cierra.

### M3 — Programación, recuperación y progresión
- Empezar con 2–3 sesiones semanales según disponibilidad, historial y tolerancia.
- Para principiantes, priorizar cuerpo completo y practicar patrones más de una vez por semana; ajustar volumen gradualmente.
- Registrar series, repeticiones válidas, variante/carga, RIR, dolor, duración y sensación de recuperación.
- Progresión doble: aumentar repeticiones dentro de un rango; al completar el rango con técnica y RIR objetivo en todas las series, subir dificultad/carga y volver al extremo bajo.
- Mantener, reducir o aumentar volumen según rendimiento, dolor, fatiga y adherencia; no reducir descansos como objetivo automático.
- Reprogramar sesión perdida sin “castigo” ni acumulación de sesiones atrasadas.

### M4 — Nutrición económica y diario
- Menús elegibles por desayuno/almuerzo/cena/merienda, con porciones, costo estimado y sustituciones.
- Marcar comida consumida solo después de confirmación; evitar doble conteo entre menú y alimentos sueltos.
- Estimar energía con ecuación y factor de actividad ajustable, mostrar rango/incertidumbre y calibrar con tendencia de peso de varias semanas.
- Proteína como rango por kg y objetivo, distribuida en comidas; priorizar comida asequible local antes que suplementos.
- No inferir déficit/superávit por un único día ni recomendar restricciones agresivas.

### M5 — Historial, analítica y reprogramación
- Calendario de sesiones realizadas/planificadas/descanso.
- Tendencias por patrón, volumen tolerado, adherencia, peso y medidas opcionales.
- Alertas de estancamiento, recuperación baja o caída de rendimiento, con downgrade temporal razonado.

### M6 — Cámara asistida (experimental y opcional)
- Prototipo posterior a la estabilización del entrenador manual.
- Detección de puntos corporales con cámara local, encuadre y privacidad explícitos.
- Indicadores aproximados (alineación/rango/ritmo), nunca diagnóstico ni promesa de precisión.
- Si hay oclusión, mala luz o baja confianza: pedir grabación alternativa o volver a guía manual.

### M7 — Identidad visual CUARTEL
- Estética terminal de defensa civil / alerta nuclear retro: negro carbón, naranja señal, verde fósforo, tipografía contundente, códigos y mensajes troll.
- Humor contra la pereza, nunca contra el cuerpo, el peso, la discapacidad o el principiante.
- Accesibilidad, contraste y legibilidad por encima del efecto visual.

### M8 — Integración, pruebas y entrega
- Pruebas unitarias de motores puros, persistencia, regresión V2, accesibilidad, orientación/tamaños y rendimiento.
- Build Android real, instalación/actualización preservando datos, prueba táctil en dispositivo.
- Cada módulo se entrega con informe, cambios, limitaciones y una prueba concreta del usuario.

## Orden de implementación

M0 → M1 → M2 → M3 → M4 → M5 → M6 → M7 → M8.  
M7 puede desarrollarse en paralelo solo cuando no retrase la corrección funcional. La cámara queda deliberadamente después de validar el sistema manual.

## Criterio de salida por módulo

Un módulo no se considera terminado por compilar solamente. Debe tener: requisitos trazables, pruebas automatizadas pertinentes, revisión de regresión, límites conocidos, documentación breve y una tarea de prueba real y concreta para el usuario cuando corresponda.

## M1 — decisiones de protocolo implementadas en la primera iteración

- Evaluación secuencial de cinco patrones: empuje horizontal, sentadilla, bisagra de cadera, tracción horizontal y estabilidad del tronco.
- Repeticiones submáximas: tope inicial de 12, con instrucción de detenerse dejando 2–3 repeticiones posibles; no buscar fallo.
- Plancha con cronómetro integrado y tope de 30 segundos, no una prueba de aguante máximo.
- Registro de calidad técnica, esfuerzo percibido aproximado y dolor/malestar.
- El nivel heredado V2 se mantiene en el valor conservador inicial para que el calendario antiguo no convierta automáticamente una puntuación en más carga. Se guardan resultados independientes por patrón y se recomienda solo un escalón relativo a la variante evaluada.
- Limitación pendiente: el entrenador de sesión M2 todavía debe consumir las bandas por patrón; el registro M1 no debe interpretarse como una prescripción final.
