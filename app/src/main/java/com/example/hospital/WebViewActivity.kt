package com.example.hospital

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.hospital.ui.theme.HospitalTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class WebViewActivity : ComponentActivity() {

    private var downloadUrl: String? = null
    private var userAgent: String? = null
    private var contentDisposition: String? = null
    private var mimeType: String? = null
    private var webViewInstance: WebView? = null
    
    // Para manejar selección de archivos
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    
    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        fileChooserCallback?.onReceiveValue(uris.toTypedArray())
        fileChooserCallback = null
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            downloadFile()
        } else {
            Toast.makeText(this, "Permiso denegado. No se puede descargar el archivo.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            HospitalTheme {
                WebViewScreen(
                    url = "http://laspuercotas.ddns.net",
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars),
                    onDownload = ::startDownload,
                    onPrint = ::printWebPage,
                    onWebViewCreated = { webViewInstance = it },
                    onFileChooser = { callback ->
                        fileChooserCallback = callback
                        fileChooserLauncher.launch("*/*")
                        true
                    }
                )
            }
        }
    }

    private fun printWebPage(webView: WebView) {
        val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val printAdapter = webView.createPrintDocumentAdapter("Documento_Hospital")
        val printAttributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        printManager.print("Documento Hospital", printAdapter, printAttributes)
    }

    private fun startDownload(url: String, userAgent: String, contentDisposition: String, mimeType: String) {
        this.downloadUrl = url
        this.userAgent = userAgent
        this.contentDisposition = contentDisposition
        this.mimeType = mimeType

        // Para Android 10+ (API 29+) no necesitamos el permiso WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            downloadFile()
        } else {
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED -> {
                    downloadFile()
                }
                else -> {
                    requestPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
    }

    private fun downloadFile() {
        downloadUrl?.let { url ->
            try {
                // Manejar URLs blob - descargar mediante JavaScript
                if (url.startsWith("blob:")) {
                    downloadBlobUrl(url)
                    return
                }
                
                // Manejar data URLs
                if (url.startsWith("data:")) {
                    handleDataUrl(url)
                    return
                }

                // Descargar usando HttpURLConnection con cookies
                downloadWithCookies(url)
                
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Error al descargar: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun downloadBlobUrl(blobUrl: String) {
        Toast.makeText(this, "Procesando archivo...", Toast.LENGTH_SHORT).show()
        
        // Intentar obtener el blob usando fetch API que tiene mejor soporte
        webViewInstance?.evaluateJavascript("""
            (function() {
                try {
                    fetch('$blobUrl')
                        .then(function(response) {
                            if (!response.ok) throw new Error('Network response was not ok');
                            return response.blob();
                        })
                        .then(function(blob) {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                var base64data = reader.result;
                                if (base64data && base64data.length > 0) {
                                    Android.saveBase64File(base64data, blob.type || 'application/octet-stream');
                                } else {
                                    Android.downloadError('Archivo vacío');
                                }
                            };
                            reader.onerror = function() {
                                Android.downloadError('Error al leer archivo');
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function(error) {
                            // Si fetch falla, intentar con XHR
                            var xhr = new XMLHttpRequest();
                            xhr.open('GET', '$blobUrl', true);
                            xhr.responseType = 'blob';
                            xhr.onload = function() {
                                if (xhr.status === 200 || xhr.status === 0) {
                                    var blob = xhr.response;
                                    var reader = new FileReader();
                                    reader.onloadend = function() {
                                        var base64data = reader.result;
                                        Android.saveBase64File(base64data, blob.type || 'application/octet-stream');
                                    };
                                    reader.readAsDataURL(blob);
                                } else {
                                    Android.downloadError('No se pudo descargar: ' + xhr.status);
                                }
                            };
                            xhr.onerror = function() {
                                Android.downloadError('Error de conexión');
                            };
                            xhr.send();
                        });
                } catch(e) {
                    Android.downloadError('Error: ' + e.message);
                }
            })();
        """.trimIndent(), null)
    }
    
    private fun handleDataUrl(dataUrl: String) {
        try {
            // Extraer datos del data URL
            val parts = dataUrl.split(",")
            if (parts.size == 2) {
                val metadata = parts[0] // data:application/pdf;base64
                val base64Data = parts[1]
                
                val mimeType = metadata.substringAfter("data:").substringBefore(";")
                saveBase64ToFile(base64Data, mimeType)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error procesando archivo", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun downloadWithCookies(url: String) {
        val cookies = CookieManager.getInstance().getCookie(url)
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        
        Toast.makeText(this, "Descargando: $fileName", Toast.LENGTH_SHORT).show()
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.setRequestProperty("User-Agent", userAgent)
                if (cookies != null) {
                    connection.setRequestProperty("Cookie", cookies)
                }
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.connect()
                
                val responseCode = connection.responseCode
                
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    val inputStream = connection.inputStream
                    
                    // Guardar en descargas
                    val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val file = File(downloadsDir, fileName)
                    
                    FileOutputStream(file).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    
                    inputStream.close()
                    connection.disconnect()
                    
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@WebViewActivity, "Descargado: $fileName", Toast.LENGTH_LONG).show()
                        
                        // Abrir el archivo
                        openDownloadedFile(file)
                    }
                } else {
                    // Si falla con HTTP, intentar con DownloadManager
                    withContext(Dispatchers.Main) {
                        downloadWithDownloadManager(url, fileName)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    // Fallback a DownloadManager
                    downloadWithDownloadManager(url, fileName)
                }
            }
        }
    }
    
    private fun downloadWithDownloadManager(url: String, fileName: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(url))
            request.setMimeType(mimeType)
            
            val cookies = CookieManager.getInstance().getCookie(url)
            if (cookies != null) {
                request.addRequestHeader("Cookie", cookies)
            }
            request.addRequestHeader("User-Agent", userAgent)
            request.setDescription("Descargando archivo...")
            request.setTitle(fileName)
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            request.setAllowedOverMetered(true)
            request.setAllowedOverRoaming(true)
            
            val downloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.enqueue(request)
            
        } catch (e: Exception) {
            // Último recurso: abrir en navegador
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                startActivity(intent)
            } catch (e2: Exception) {
                Toast.makeText(this, "No se puede descargar el archivo", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun openDownloadedFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType ?: getMimeType(file.name))
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            startActivity(intent)
        } catch (e: Exception) {
            // Si no puede abrir, al menos notificar que se descargó
            Toast.makeText(this, "Archivo guardado en Descargas", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun getMimeType(fileName: String): String {
        return when {
            fileName.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            fileName.endsWith(".doc", ignoreCase = true) -> "application/msword"
            fileName.endsWith(".docx", ignoreCase = true) -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            fileName.endsWith(".xls", ignoreCase = true) -> "application/vnd.ms-excel"
            fileName.endsWith(".xlsx", ignoreCase = true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            fileName.endsWith(".png", ignoreCase = true) -> "image/png"
            fileName.endsWith(".jpg", ignoreCase = true) || fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            else -> "application/octet-stream"
        }
    }
    
    fun saveBase64ToFile(base64Data: String, mimeType: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val decodedBytes = Base64.decode(base64Data, Base64.DEFAULT)
                val extension = getExtensionFromMimeType(mimeType)
                val fileName = "documento_${System.currentTimeMillis()}.$extension"
                
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, fileName)
                
                FileOutputStream(file).use { outputStream ->
                    outputStream.write(decodedBytes)
                }
                
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@WebViewActivity, "Descargado: $fileName", Toast.LENGTH_LONG).show()
                    openDownloadedFile(file)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@WebViewActivity, "Error al guardar archivo", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    private fun getExtensionFromMimeType(mimeType: String): String {
        return when (mimeType) {
            "application/pdf" -> "pdf"
            "application/msword" -> "doc"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.ms-excel" -> "xls"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "text/plain" -> "txt"
            else -> "bin"
        }
    }
}

@Composable
fun WebViewScreen(
    url: String,
    modifier: Modifier = Modifier,
    onDownload: (url: String, userAgent: String, contentDisposition: String, mimeType: String) -> Unit,
    onPrint: (WebView) -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>) -> Boolean
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                onWebViewCreated(this)
                
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript("""
                            (function() {
                                // Estilos para el footer
                                var style = document.createElement('style');
                                style.innerHTML = `
                                    footer, .footer, [class*="footer"] {
                                        position: relative !important;
                                        bottom: auto !important;
                                    }
                                    body, html {
                                        min-height: 100vh !important;
                                        height: auto !important;
                                    }
                                    .menu-container, [class*="menu-container"] {
                                        min-height: auto !important;
                                        height: auto !important;
                                    }
                                `;
                                document.head.appendChild(style);
                                
                                // Interceptar window.print()
                                window.printPage = window.print;
                                window.print = function() {
                                    Android.print();
                                };
                                
                                // Interceptar creación de enlaces de descarga con blob
                                var originalCreateObjectURL = URL.createObjectURL;
                                var blobStore = {};
                                
                                URL.createObjectURL = function(blob) {
                                    var url = originalCreateObjectURL.call(URL, blob);
                                    blobStore[url] = blob;
                                    return url;
                                };
                                
                                // Interceptar clicks en enlaces de descarga
                                document.addEventListener('click', function(e) {
                                    var target = e.target;
                                    while (target && target.tagName !== 'A') {
                                        target = target.parentElement;
                                    }
                                    if (target && target.href && target.href.startsWith('blob:')) {
                                        e.preventDefault();
                                        e.stopPropagation();
                                        
                                        var blobUrl = target.href;
                                        var blob = blobStore[blobUrl];
                                        
                                        if (blob) {
                                            var reader = new FileReader();
                                            reader.onloadend = function() {
                                                Android.saveBase64File(reader.result, blob.type || 'application/octet-stream');
                                            };
                                            reader.readAsDataURL(blob);
                                        } else {
                                            // Si no tenemos el blob en store, intentar fetch
                                            fetch(blobUrl)
                                                .then(function(r) { return r.blob(); })
                                                .then(function(b) {
                                                    var reader = new FileReader();
                                                    reader.onloadend = function() {
                                                        Android.saveBase64File(reader.result, b.type || 'application/octet-stream');
                                                    };
                                                    reader.readAsDataURL(b);
                                                })
                                                .catch(function(err) {
                                                    Android.downloadError('No se pudo obtener el archivo');
                                                });
                                        }
                                        return false;
                                    }
                                }, true);
                                
                                // También interceptar el método click() programático
                                var originalClick = HTMLAnchorElement.prototype.click;
                                HTMLAnchorElement.prototype.click = function() {
                                    if (this.href && this.href.startsWith('blob:')) {
                                        var blobUrl = this.href;
                                        var blob = blobStore[blobUrl];
                                        
                                        if (blob) {
                                            var reader = new FileReader();
                                            reader.onloadend = function() {
                                                Android.saveBase64File(reader.result, blob.type || 'application/octet-stream');
                                            };
                                            reader.readAsDataURL(blob);
                                        } else {
                                            fetch(blobUrl)
                                                .then(function(r) { return r.blob(); })
                                                .then(function(b) {
                                                    var reader = new FileReader();
                                                    reader.onloadend = function() {
                                                        Android.saveBase64File(reader.result, b.type || 'application/octet-stream');
                                                    };
                                                    reader.readAsDataURL(b);
                                                })
                                                .catch(function(err) {
                                                    Android.downloadError('No se pudo obtener el archivo');
                                                });
                                        }
                                        return;
                                    }
                                    return originalClick.call(this);
                                };
                            })();
                        """.trimIndent(), null)
                    }
                    
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val requestUrl = request?.url?.toString() ?: return false
                        
                        // Manejar URLs de impresión
                        if (requestUrl.contains("print") || requestUrl.startsWith("intent:")) {
                            view?.let { onPrint(it) }
                            return true
                        }
                        
                        // Manejar enlaces externos (tel:, mailto:, etc.)
                        if (requestUrl.startsWith("tel:") || 
                            requestUrl.startsWith("mailto:") || 
                            requestUrl.startsWith("whatsapp:")) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(requestUrl))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                            return true
                        }
                        
                        return false
                    }
                }
                
                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                        val newWebView = WebView(view.context).apply {
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val reqUrl = request.url.toString()
                                    
                                    // Si es un PDF u otro archivo descargable, manejarlo
                                    if (reqUrl.endsWith(".pdf") || reqUrl.endsWith(".doc") || 
                                        reqUrl.endsWith(".docx") || reqUrl.endsWith(".xls") ||
                                        reqUrl.endsWith(".xlsx")) {
                                        onDownload(reqUrl, settings.userAgentString, "", "application/octet-stream")
                                        return true
                                    }
                                    
                                    val browserIntent = Intent(Intent.ACTION_VIEW, request.url)
                                    context.startActivity(browserIntent)
                                    return true
                                }
                            }
                        }
                        val transport = resultMsg.obj as WebView.WebViewTransport
                        transport.webView = newWebView
                        resultMsg.sendToTarget()
                        return true
                    }
                    
                    // Manejar selección de archivos para formularios
                    override fun onShowFileChooser(
                        webView: WebView?,
                        filePathCallback: ValueCallback<Array<Uri>>?,
                        fileChooserParams: FileChooserParams?
                    ): Boolean {
                        filePathCallback?.let {
                            return onFileChooser(it)
                        }
                        return false
                    }
                }
                
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(false)
                settings.allowFileAccess = true
                settings.allowContentAccess = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(true)
                
                // Obtener referencia a la Activity para el JavaScript interface
                val activity = context as? WebViewActivity
                
                // Agregar interface para manejar impresión y descargas desde JavaScript
                val webViewRef = this
                addJavascriptInterface(object {
                    @android.webkit.JavascriptInterface
                    fun print() {
                        webViewRef.post {
                            onPrint(webViewRef)
                        }
                    }
                    
                    @android.webkit.JavascriptInterface
                    fun saveBase64File(base64Data: String, mimeType: String) {
                        // Extraer solo los datos base64 si viene con el prefijo data:
                        val cleanBase64 = if (base64Data.contains(",")) {
                            base64Data.substringAfter(",")
                        } else {
                            base64Data
                        }
                        activity?.saveBase64ToFile(cleanBase64, mimeType)
                    }
                    
                    @android.webkit.JavascriptInterface
                    fun downloadError(message: String) {
                        webViewRef.post {
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }, "Android")

                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                    onDownload(downloadUrl, userAgent, contentDisposition, mimetype)
                }

                loadUrl(url)
            }
        },
        modifier = modifier.fillMaxSize()
    )
}
