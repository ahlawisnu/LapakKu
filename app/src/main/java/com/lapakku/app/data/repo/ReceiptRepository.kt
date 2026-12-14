package com.lapakku.app.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Menyimpan kwitansi & tanda tangan ke penyimpanan privat aplikasi
 * (getExternalFilesDir/Pictures/LapakKu) — tidak butuh izin runtime.
 */
@Singleton
class ReceiptRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class SavedReceipt(
        val internalFile: File,
        val customFolderError: String? = null
    )

    private val receiptDir: File
        get() = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LapakKu/receipts").apply { mkdirs() }

    private val signatureDir: File
        get() = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LapakKu/signatures").apply { mkdirs() }

    fun listReceipts(): List<File> =
        receiptDir.listFiles { f -> f.extension in setOf("png", "jpg") }?.sortedByDescending { it.lastModified() }.orEmpty()

    suspend fun saveReceipt(
        bitmap: Bitmap,
        fileName: String,
        format: Bitmap.CompressFormat,
        customFolderUri: Uri? = null
    ): Result<SavedReceipt> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ext = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
                val safe = fileName.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val fileNameWithExtension = "$safe.$ext"
                val imageBytes = ByteArrayOutputStream().use { out ->
                    check(bitmap.compress(format, if (format == Bitmap.CompressFormat.PNG) 100 else 92, out)) {
                        "Gagal mengubah kwitansi menjadi gambar."
                    }
                    out.toByteArray()
                }

                val internalFile = File(receiptDir, fileNameWithExtension)
                FileOutputStream(internalFile).use { it.write(imageBytes) }

                val customFolderError = customFolderUri?.let { folderUri ->
                    runCatching {
                        val parentDocumentUri = DocumentsContract.buildDocumentUriUsingTree(
                            folderUri,
                            DocumentsContract.getTreeDocumentId(folderUri)
                        )
                        val mimeType = if (ext == "png") "image/png" else "image/jpeg"
                        val customFileUri = DocumentsContract.createDocument(
                            context.contentResolver,
                            parentDocumentUri,
                            mimeType,
                            fileNameWithExtension
                        ) ?: error("Folder tujuan tidak dapat membuat file.")
                        context.contentResolver.openOutputStream(customFileUri)?.use {
                            it.write(imageBytes)
                        } ?: error("File di folder tujuan tidak dapat dibuka.")
                    }.fold(
                        onSuccess = { null },
                        onFailure = { it.message ?: "Gagal menyimpan salinan di folder pilihan." }
                    )
                }

                SavedReceipt(internalFile, customFolderError)
            }
        }

    suspend fun saveSignatureFromUri(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Gagal membaca gambar tanda tangan.")
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("Format gambar tidak didukung.")
            val file = File(signatureDir, "signature_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            file
        }
    }

    suspend fun loadSignature(file: File): Bitmap? = withContext(Dispatchers.IO) {
        if (file.exists()) BitmapFactory.decodeFile(file.path) else null
    }

    suspend fun loadLastSignature(): Bitmap? = withContext(Dispatchers.IO) {
        signatureDir.listFiles { f -> f.extension == "png" }
            ?.maxByOrNull { it.lastModified() }
            ?.let { BitmapFactory.decodeFile(it.path) }
    }

    fun receiptPathForDisplay(file: File): String = file.absolutePath
}