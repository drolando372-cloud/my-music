# CUARTEL V3 — Estado de trabajo

## Base recuperada
- Fuente: `Cuartel-v2.zip` (20.776 bytes).
- APK de referencia: `Cuartel-APK.zip` (7.594.671 bytes; contiene `app-debug.apk`).
- Kotlin + Jetpack Compose; namespace/applicationId `com.cuartel.app`; compileSdk 34; minSdk 24; Java 17; Compose BOM 2024.06.00.
- V2 source files: `Data.kt`, `MainActivity.kt`, `Anim.kt`.

## Auditoría confirmada
- `Data.kt`: clasificación por suma de umbrales de flexiones/sentadillas/plancha; progresión fija; TDEE usa factor basado en nivel.
- `MainActivity.kt`: prueba V2 en formulario de tres campos; cronómetro de plancha externo; botón “completar serie” suma las reps prescritas sin medirlas; el RIR se pregunta en tres categorías.
- `ROUTINES["C"]`: incluye `Press militar` dentro de Tirón.
- `Anim.kt`: animación 2D de dos poses en bucle, no sincronizada con fases reales de repetición.

## M0 completado
- `docs/CUARTEL_V3_PLAN_MAESTRO.md`
- `docs/BASE_CIENTIFICA_V3.md`
- Registro de defectos y orden modular.

## M1 — candidato corregido Alpha 2
- Introducción actualizada: cinco patrones y sin clasificación global Recluta/Guerrero/Comando.
- Motor valida coherencia entre patrón y métrica; una prueba de segundos solo corresponde a estabilidad del tronco y no admite RIR.
- Dolor, mareo y falta de aire inusual quedan diferenciados y requieren revisión; detenerse voluntariamente no se interpreta como incapacidad.
- La prueba de tracción permite omitir el registro si no hay equipo seguro; queda como `NOT_ASSESSED`, sin inferir capacidad ni progresar.
- Persistencia por patrón con esquema versionado: decisión, variante probada, recomendación, puntuación, métrica, calidad, RIR, motivo de detención, revisión y fecha.
- Compatibilidad de lectura con el formato anterior de resultados guardados; los registros antiguos se identifican como incompletos.
- La recomendación previa se propone al repetir la evaluación; si había alerta de seguridad, no se preselecciona la variante anterior y se muestra advertencia.
- Pantalla de resultados muestra variante probada, puntuación y recomendación; explica que no modifica automáticamente la rutina heredada.
- Eliminada la función agregada `levelFrom()` que clasificaba por suma de flexiones, sentadillas y plancha.
- Motor aislado: **13/13 smoke checks Kotlin aprobados** en este entorno; 14 pruebas JUnit quedan definidas para CI.
- Versionado histórico M1: versionCode 4, versionName `3.0-alpha2`.

## M1 — primera implementación candidata (Alpha 1)
- Evaluación secuencial de cinco patrones; la tercera prueba es Plancha y tiene cronómetro integrado de 30 s.
- Gráficos animados para empuje, sentadilla, plancha, bisagra y tracción.
- Registro de calidad técnica, RIR aproximado y dolor/malestar.
- Resultados separados por patrón; la recomendación se calcula respecto de la variante exacta evaluada; dolor o síntomas detienen la evaluación. Se elimina la etiqueta automática “Comando”.
- Motor de evaluación aislado: `app/src/main/java/com/cuartel/app/domain/Assessment.kt`.
- Pruebas JUnit: `app/src/test/java/com/cuartel/app/domain/AssessmentEngineTest.kt`.
- Smoke tests aislados del motor Kotlin: **9/9 aprobados**.
- Versionado histórico: versionCode 3, versionName `3.0-alpha1`.
- Script Termux: `build_cuartel.sh`.
- Prueba guiada de usuario: `docs/PRUEBA_USUARIO_M1.md`.

## M2 — entrenador de sesión (candidato en desarrollo)
- El ejercicio ahora exige confirmar que la persona está lista antes de cada serie.
- Tempo guiado 2-1-2 con fases de bajada, pausa y subida; cada repetición requiere confirmación manual después del ciclo. No se afirma detección automática del movimiento.
- Se puede repetir un ciclo si no se completó correctamente o terminar la serie antes del objetivo; solo se contabilizan repeticiones confirmadas.
- Registro por serie de repeticiones, calidad técnica, RIR y dolor; el RIR se consulta después de cada serie.
- Descanso cronometrado entre series con confirmación de recuperación; límite máximo de sesión de 75 minutos.
- Motor `SessionEngine` separado: solo sugiere progresión si todas las series cumplen objetivo, técnica limpia y RIR ≥3; dolor requiere revisión. La progresión no se aplica automáticamente; queda pendiente para M3.
- Corregida la rutina Tirón: Press militar pasa a Empuje y se añade Pájaros inclinados a Tirón.
- Motor aislado: **6/6 smoke checks Kotlin aprobados**; 6 pruebas JUnit añadidas para CI.
- Versión integrada candidata M1+M2: versionCode 5, versionName `3.0-alpha3`.

## Límites de validación
No hay Gradle ni Android SDK disponibles en este entorno. El motor de evaluación se compiló con `kotlinc` y pasó 13 comprobaciones aisladas; el motor de sesión pasó 6 comprobaciones aisladas. La interfaz Compose, el test runner JUnit, el APK y la persistencia real aún no se han validado con Android SDK/Gradle. La compilación debe ejecutarse en GitHub Actions antes de instalar. No considerar esta Alpha 3 una versión certificada hasta superar compilación y pruebas en dispositivo.
