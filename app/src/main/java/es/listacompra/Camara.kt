package es.listacompra

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Escáner de documentos de Google (recorta y endereza; no necesita permiso de cámara). Hasta 4 fotos: un ticket largo se
 * puede hacer en varias, de arriba abajo, y se unen en una sola imagen. Devuelve una función para lanzarlo.
 */
@Composable
fun escanerDeDocumentos(alTerminar: (Uri) -> Unit, alFallar: (String) -> Unit): () -> Unit {
    val contexto = LocalContext.current
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val paginas = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.map { it.imageUri }.orEmpty()
        if (paginas.isEmpty()) return@rememberLauncherForActivityResult
        try {
            alTerminar(if (paginas.size == 1) paginas[0] else unirEnVertical(contexto, paginas))
        } catch (e: Exception) {
            alFallar("No se pudieron unir las fotos: ${e.message}")
        }
    }
    return {
        val opciones = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(4)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        val actividad = contexto as Activity
        GmsDocumentScanning.getClient(opciones).getStartScanIntent(actividad)
            .addOnSuccessListener { lanzador.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { alFallar("No se pudo abrir el escáner: ${it.message}") }
    }
}

/** Une las fotos una debajo de otra (mismo ancho) en un JPEG de la caché. */
fun unirEnVertical(contexto: Context, uris: List<Uri>): Uri {
    val ancho = 1400
    val trozos = uris.map { uri ->
        val b = contexto.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
        Bitmap.createScaledBitmap(b, ancho, (b.height * ancho.toFloat() / b.width).toInt(), true)
    }
    val total = Bitmap.createBitmap(ancho, trozos.sumOf { it.height }, Bitmap.Config.RGB_565)
    val lienzo = Canvas(total)
    lienzo.drawColor(Color.WHITE)
    var y = 0f
    for (t in trozos) { lienzo.drawBitmap(t, 0f, y, null); y += t.height }
    val destino = File(contexto.cacheDir, "unidas_${System.currentTimeMillis()}.jpg")
    destino.outputStream().use { total.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    return Uri.fromFile(destino)
}

/** Texto de la foto leído en el propio móvil (ML Kit, sin internet). */
suspend fun textoDeLaFoto(contexto: Context, uri: Uri): String = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { c ->
        val imagen = InputImage.fromFilePath(contexto, uri)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(imagen)
            .addOnSuccessListener { c.resume(it.text) }
            .addOnFailureListener { c.resumeWithException(it) }
    }
}

/** Lee un QR con el lector de Google (sin permiso de cámara). */
fun leerQr(contexto: Context, alLeer: (String) -> Unit, alFallar: (String) -> Unit) {
    val opciones = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    GmsBarcodeScanning.getClient(contexto, opciones).startScan()
        .addOnSuccessListener { b -> b.rawValue?.let(alLeer) ?: alFallar("El QR está vacío") }
        .addOnFailureListener { alFallar("No se pudo leer el QR: ${it.message}") }
}

/** El texto del primer QR de una imagen de la galería (para emparejar sin otra pantalla), o null. */
suspend fun qrDeLaImagen(contexto: Context, uri: Uri): String? = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { c ->
        val opciones = com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        com.google.mlkit.vision.barcode.BarcodeScanning.getClient(opciones).process(InputImage.fromFilePath(contexto, uri))
            .addOnSuccessListener { lista -> c.resume(lista.firstOrNull()?.rawValue) }
            .addOnFailureListener { c.resumeWithException(it) }
    }
}
