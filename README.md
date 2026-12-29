# LASER ARENA AR

Base Android inicial: cámara, retícula superpuesta y conexión multijugador TCP por Wi-Fi/hotspot local.

- Application ID: `com.frankdavila.laserarenaar`
- Kotlin / Java 17
- compileSdk / targetSdk: 35
- minSdk: 26
- Puerto LAN: 47777
- Capacidad prevista: anfitrión + 7 clientes

Esta primera base incluye vista previa de cámara, selector de modos y conexión local anfitrión/cliente. Todavía no incorpora detección espacial ARCore, anclajes compartidos, enemigos 3D ni reglas completas de puntuación. Se desarrollarán y probarán por etapas.

Compilación: `gradle :app:assembleDebug` con Gradle 8.9.
