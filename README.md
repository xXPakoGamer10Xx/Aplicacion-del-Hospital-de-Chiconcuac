# Hospital de Chiconcuac 🏥

Esta es una aplicación nativa de Android desarrollada en **Kotlin** que funciona como un contenedor (wrapper) para un sistema web hospitalario. La aplicación permite a los usuarios acceder a la plataforma web a través de una interfaz móvil optimizada, gestionando la navegación y el manejo de archivos.

## 📱 Características

- **Pantalla de Inicio (Splash Screen):** Una bienvenida visual mientras la aplicación carga los recursos necesarios.
- **Navegación Web Integrada:** Utiliza `WebView` para renderizar la aplicación web del hospital de manera fluida dentro de la app nativa.
- **Gestión de Archivos:** Soporte para descarga y subida de archivos (imágenes, documentos, etc.) directamente desde la interfaz web.
- **Interfaz Moderna:** Utiliza componentes de **Jetpack Compose** para la interfaz de usuario nativa.
- **Soporte de Red:** Configuración de seguridad para permitir tráfico y descargas.

## 🛠️ Tecnologías Utilizadas

- **Lenguaje:** [Kotlin](https://kotlinlang.org/)
- **UI Toolkit:** [Jetpack Compose](https://developer.android.com/jetpack/compose) & XML (para configuraciones de manifiesto y temas).
- **Componentes Clave:**
  - `WebView`: Para la visualización del contenido web.
  - `SplashActivity`: Para la pantalla de carga inicial.
- **Build System:** Gradle (Kotlin DSL).
- **Target SDK:** Android 16 (API 36).
- **Min SDK:** Android 12 (API 31).

## 🔐 Permisos

La aplicación requiere los siguientes permisos para funcionar correctamente:

- `INTERNET`: Para acceder al sistema web.
- `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`: Para descargar y guardar archivos médicos o reportes.
- `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`: Para permitir la subida de archivos multimedia en dispositivos con Android 13+.
- `DOWNLOAD_WITHOUT_NOTIFICATION`: Para gestionar descargas en segundo plano.

## 🚀 Instalación y Configuración

1. **Clonar el repositorio:**
   ```bash
   git clone https://github.com/tu-usuario/hospital-app.git
   ```

2. **Abrir en Android Studio:**
   - Abre Android Studio.
   - Selecciona "Open" y navega hasta la carpeta del proyecto clonado.

3. **Construir el proyecto:**
   - Espera a que Gradle sincronice las dependencias.
   - Ve a `Build > Make Project`.

4. **Ejecutar:**
   - Conecta tu dispositivo Android o inicia un emulador.
   - Haz clic en el botón "Run" (▶️).

## 📂 Estructura del Proyecto

- `SplashActivity.kt`: Actividad de entrada que muestra el logo o animación de carga.
- `WebViewActivity.kt`: Actividad principal que aloja el navegador web.
- `MainActivity.kt`: Actividad base (si aplica).
- `ui/theme`: Definiciones de tema, colores y tipografía usando Jetpack Compose.

## 🤝 Contribución

Las contribuciones son bienvenidas. Por favor, abre un issue primero para discutir lo que te gustaría cambiar.

## 📄 Licencia

[MIT](https://choosealicense.com/licenses/mit/)
