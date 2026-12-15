# Pétalo para Galaxy Watch 🌸⌚

App de Pétalo para Galaxy Watch 4 en adelante (Wear OS 3+). Es la compañera de la app del teléfono, que está en el repositorio **appAndres**.

## Qué hace

- Pantalla rosa con el día del ciclo y cuánto falta para la regla.
- Registro rápido desde la muñeca: empezó o terminó la regla, ánimo, dolor, flujo y pastilla.
- Mosaico **Pétalo: ciclo** y una complicación para la esfera.
- Lo que se registra en el reloj se guarda en el teléfono. El reloj no tiene internet propio para Pétalo: habla con el teléfono por Google Play services.

## Bajar el APK

1. En GitHub abre **Actions > Compilar Pétalo reloj** y entra a la última ejecución en verde.
2. En **Artifacts** descarga **petalo-reloj-apk** y descomprímelo: adentro está `wear-debug.apk`.

## Instalar en el reloj

El reloj no instala archivos sueltos con un toque, así que se instala con `adb` desde una computadora:

1. En el reloj: **Ajustes > Acerca del reloj > Software** y toca 5 veces **Versión de software** para activar el modo desarrollador.
2. En **Ajustes > Opciones de desarrollador** activa **Depuración ADB** y **Depuración por Wi-Fi**. El reloj y la computadora deben estar en el mismo Wi-Fi.
3. Toca **Vincular nuevo dispositivo** y en la computadora escribe:
   ```
   adb pair IP:PUERTO_DE_VINCULACION
   adb connect IP:PUERTO
   adb install wear-debug.apk
   ```
   El puerto para vincular y el puerto para conectar son distintos; el reloj muestra los dos.
4. En el teléfono, abre Pétalo > **Ajustes > Galaxy Watch y Samsung Health** y activa **Sincronizar con el reloj**.
5. En el reloj, mantén presionada la esfera para agregar la complicación, o desliza para agregar el mosaico **Pétalo: ciclo**.

## Importante: la misma llave en los dos repositorios

Android solo deja que el teléfono y el reloj se hablen si las dos apps están firmadas con **la misma llave**. Cada compilación sin llave fija usa una llave temporal distinta, así que el reloj no sincroniza con un teléfono compilado en otro repositorio.

Para que funcione, crea una llave una sola vez y pon los mismos 4 secretos en **appAndres** y en **appAndresRelog** (Settings > Secrets and variables > Actions):

```
keytool -genkeypair -v -keystore petalo.jks -alias petalo -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 petalo.jks > petalo.b64
```

| Secreto | Valor |
|---|---|
| `PETALO_KEYSTORE` | el contenido de `petalo.b64` |
| `PETALO_KEYSTORE_PASSWORD` | la contraseña de la llave |
| `PETALO_KEY_ALIAS` | `petalo` |
| `PETALO_KEY_PASSWORD` | la contraseña de la llave |

Guarda `petalo.jks` en un lugar seguro y no la subas al repositorio. Después vuelve a compilar los dos repositorios (Actions > Run workflow) e instala los APKs nuevos. Con la llave fija, las próximas actualizaciones se instalan encima sin perder datos.

## Estructura

```
core/   Kotlin puro: modelos, predicciones y protocolo del reloj (con pruebas)
wear/   Reloj: Compose para Wear OS, Tiles y complicaciones
```

`core` es una copia del mismo módulo de **appAndres**. Si cambias el protocolo del reloj en un repositorio, cópialo también al otro.

## Compilar en tu computadora

Con Android Studio abre la carpeta y ejecuta `wear`. Desde la terminal:

```
./gradlew :wear:assembleDebug
```
