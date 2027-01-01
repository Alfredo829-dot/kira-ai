# Librerías (sin Gradle)

API oficial de **Shizuku 13.1.5**, descargada de Maven Central el 2027-01-01:

- `dev.rikka.shizuku:api:13.1.5` → `shizuku-api-13.1.5.jar`
- `dev.rikka.shizuku:provider:13.1.5` → `shizuku-provider-13.1.5.jar`
- `dev.rikka.shizuku:aidl:13.1.5` → `shizuku-aidl-13.1.5.jar`
- `dev.rikka.shizuku:shared:13.1.5` → `shizuku-shared-13.1.5.jar`

Cada jar es el `classes.jar` extraído de su AAR oficial
(`https://repo1.maven.org/maven2/dev/rikka/shizuku/<módulo>/13.1.5/`).
`app/build.sh` los pone en el classpath de `javac` y como entrada de `d8`.
La dependencia `androidx.annotation` es solo de anotaciones en tiempo de
compilación; no se incluye en el APK.

Uso: modo privilegiado **opcional** (2.6.0) para vigilar la red propia
(MACs con `ip neigh`, interfaces, etc.). Sin Shizuku, Kira funciona igual.
