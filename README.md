# Pétalo para relojes Wear OS 🌸⌚

App de Pétalo para relojes con Wear OS 3 o más nuevo: Galaxy Watch 4 en adelante, Pixel Watch y otros Wear OS 3+. Es la compañera de la app del teléfono, que está en el repositorio **appAndres**.

## Qué hace

- Pantalla rosa con el día del ciclo y cuánto falta para la regla.
- Registro rápido desde la muñeca: empezó o terminó la regla, ánimo, dolor, dolor de cabeza, flujo y pastilla.
- Mosaico **Pétalo: ciclo** y una complicación para la esfera.
- **Mi cuerpo 💓:** los sensores del reloj (ver abajo). Funciona aunque el teléfono no esté cerca.
- Otros relojes (Garmin, Fitbit, Xiaomi, Amazfit, Withings, Oura, Whoop, Polar, Coros) no reciben la app, pero si su app oficial comparte datos con **Health Connect**, Pétalo los lee en el teléfono. Apple Watch no es compatible con Android.
- Lo que se registra en el reloj se guarda en el teléfono. El reloj no tiene internet propio para Pétalo: habla con el teléfono por Google Play services.

## Descarga directa

Última versión: https://github.com/Christopherge0/appAndresRelog/releases/download/apk-ultima/petalo-reloj.apk

## Paso a paso para instalarla en el reloj de ella (con adb, gratis)

Haz los pasos en este orden. Los pasos 1 a 3 se hacen **una sola vez**.

### 1. Crea una llave de firma (una sola vez)

El teléfono y el reloj solo se hablan si las dos apps están firmadas con **la misma llave**. Sin llave fija, cada compilación usa una llave distinta y no sincronizan.

En tu compu, con Android Studio o un JDK instalado, abre una terminal y escribe:

```
keytool -genkeypair -v -keystore petalo.jks -alias petalo -keyalg RSA -keysize 2048 -validity 10000
```

Te pide una contraseña y unos datos (pueden ser cualquiera). Luego convierte la llave a texto:

- **Windows (PowerShell):**
  ```
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("petalo.jks")) | Set-Content petalo.b64
  ```
- **Mac o Linux:**
  ```
  base64 -w0 petalo.jks > petalo.b64
  ```

Guarda `petalo.jks` y la contraseña en un lugar seguro. **No los subas al repositorio.**

### 2. Pon los mismos 4 secretos en los dos repositorios

En GitHub, en **appAndres** y también en **appAndresRelog**: **Settings > Secrets and variables > Actions > New repository secret**.

| Secreto | Valor |
|---|---|
| `PETALO_KEYSTORE` | todo el contenido de `petalo.b64` |
| `PETALO_KEYSTORE_PASSWORD` | la contraseña de la llave |
| `PETALO_KEY_ALIAS` | `petalo` |
| `PETALO_KEY_PASSWORD` | la contraseña de la llave |

Después, en cada repositorio, abre **Actions**, elige el flujo y toca **Run workflow** para compilar de nuevo con la llave.

### 3. Instala adb en tu compu (una sola vez)

Descarga **SDK Platform-Tools** de la página oficial de Android (developer.android.com/tools/releases/platform-tools), descomprímelo y abre una terminal dentro de esa carpeta. En Windows los comandos se escriben como `.\adb` en lugar de `adb`.

### 4. Instala la app del teléfono

1. En Pétalo del teléfono de ella: **Ajustes > Tus datos > Guardar respaldo**.
2. Desinstala la Pétalo vieja (estaba firmada con otra llave).
3. Baja el APK nuevo de **appAndres > Actions > Compilar Pétalo > petalo-apks** e instala `app-debug.apk`.
4. Abre Pétalo y usa **Restaurar respaldo**.

### 5. Prepara el reloj de ella

1. En el reloj: **Ajustes > Acerca del reloj > Software** y toca 5 veces **Versión de software** hasta que diga que el modo desarrollador está activo.
2. En **Ajustes > Opciones de desarrollador** activa **Depuración ADB** y **Depuración por Wi-Fi**.
3. El reloj y tu compu deben estar en **el mismo Wi-Fi**.

### 6. Instala la app del reloj

1. Baja el APK de **appAndresRelog > Actions > Compilar Pétalo reloj > petalo-reloj-apk** y descomprímelo: adentro está `wear-debug.apk`. Ponlo en la carpeta de adb.
2. En el reloj, dentro de **Depuración por Wi-Fi**, toca **Vincular nuevo dispositivo**. Aparecen una IP, un puerto y un código de 6 números.
3. En la compu escribe (con la IP y el puerto de vinculación que ves en el reloj) y luego el código:
   ```
   adb pair 192.168.1.50:41234
   ```
4. Vuelve a la pantalla de **Depuración por Wi-Fi**: ahí aparece otra IP y **otro puerto** (el de conexión). Escribe:
   ```
   adb connect 192.168.1.50:37000
   adb install wear-debug.apk
   ```
   Cuando diga `Success`, ya está instalada. (Los números son de ejemplo: usa los de tu reloj.)

### 7. Actívala

1. En el teléfono de ella: Pétalo > **Ajustes > Galaxy Watch y Samsung Health** > activa **Sincronizar con el reloj**.
2. En el reloj abre Pétalo una vez. Para el mosaico, desliza en la esfera y agrega **Pétalo: ciclo**. Para la complicación, mantén presionada la esfera > **Personalizar**.
3. Cuando termines, puedes apagar **Depuración ADB** en el reloj para que no gaste batería.

### Para actualizar más adelante

Con la llave fija ya no hay que desinstalar nada ni se pierden datos:

- **Teléfono:** baja el APK nuevo e instálalo encima.
- **Reloj:** vuelve a activar **Depuración por Wi-Fi** y repite el paso 6 (`adb pair` solo hace falta si el reloj lo pide de nuevo).

### Si algo falla

- **`adb pair` no conecta:** revisa que estén en el mismo Wi-Fi y que uses el puerto de **vinculación**, no el de conexión.
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`:** el reloj tiene una versión firmada con otra llave. Desinstala Pétalo del reloj (`adb uninstall com.petalo.ciclo`) y vuelve a instalar.
- **El reloj dice que abras Pétalo en el teléfono:** revisa que la sincronización esté activa y que las dos apps se compilaron **después** de poner los secretos.

## Mi cuerpo: sensores del Galaxy Watch

Usa **Health Services** de Wear OS, que viene en todos los Galaxy Watch con Wear OS (del 4 en adelante). Al abrir **Mi cuerpo** la app le pregunta al reloj qué sensores tiene y **solo muestra lo que ese modelo mide**. Los datos se quedan en el reloj.

| Dato | Galaxy Watch 4 en adelante |
|---|---|
| Pulso en vivo (con corazón que late a su ritmo) | Sí |
| Pulso durante el día, mínimo y máximo de hoy | Sí (necesita el permiso «Pulso todo el día») |
| Pasos, distancia, energía y pisos de hoy | Sí, si el reloj los ofrece |
| Cuánto durmió anoche | Si el reloj avisa cuándo se duerme y despierta; si no, no aparece |

Permisos: la primera vez pide **sensores corporales** y **actividad física**. El pulso de todo el día pide un permiso aparte (en el reloj elige «Permitir todo el tiempo»). En Galaxy Watch con Wear OS 6 (como el Watch 8) se piden los permisos nuevos de salud; la app ya los incluye.

**Lo que no se usa y por qué:** la temperatura de la piel (Watch 5 en adelante), el ECG, la composición corporal, la actividad electrodérmica (Watch 8) y el oxígeno en sangre medido a pedido solo se pueden leer con el **Samsung Health Sensor SDK**. Ese kit se baja con cuenta de Samsung y, para repartir una app que lo use, Samsung pide aprobarla como socia. Por eso Pétalo no lo usa. El oxígeno, el sueño completo y el pulso que guarda Samsung Health sí se ven en el teléfono, en la tarjeta **Tu cuerpo** de la app principal (vía Health Connect).

## Estructura

```
core/   Kotlin puro: modelos, predicciones y protocolo del reloj (con pruebas)
wear/   Reloj: Compose para Wear OS, Tiles, complicaciones y sensores (body/)
```

En `wear/body/`: `SensorsManager` (gestor y fachada de Health Services: capacidades, pulso en vivo, registro en segundo plano), `BodyStore` (repositorio local), `PassiveBodyService` (recibe los datos de fondo) y `BootReceiver` (lo reactiva al reiniciar).

`core` es una copia del mismo módulo de **appAndres**. Si cambias el protocolo del reloj en un repositorio, cópialo también al otro.

## Compilar en tu computadora

Con Android Studio abre la carpeta y ejecuta `wear`. Desde la terminal:

```
./gradlew :wear:assembleDebug
```
