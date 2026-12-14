package io.github.zzeehhqo59.yt

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.database.BackupCodec
import io.github.zzeehhqo59.yt.core.database.BackupLimitException
import io.github.zzeehhqo59.yt.core.database.LibraryBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupMessage { EXPORTED, IMPORTED, EXPORT_FAILED, EXPORT_LIMIT, INVALID_FILE, IMPORT_FAILED }
internal data class BackupUiState(val busy: Boolean = false, val preview: LibraryBackup? = null, val message: BackupMessage? = null, val takeout: TakeoutResult? = null)

internal class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val library = AppGraph.library(application)
    private val resolver = application.contentResolver
    private val mutable = MutableStateFlow(BackupUiState())
    val state = mutable.asStateFlow()

    fun export(uri: Uri) {
        if (mutable.value.busy) return
        mutable.value = BackupUiState(busy = true)
        viewModelScope.launch {
            try {
                val backup = library.exportLibrary()
                withContext(Dispatchers.IO) {
                    // Validate and stage the complete backup before opening the destination.
                    val temp = java.io.File.createTempFile("yt-library-", ".json", getApplication<Application>().cacheDir)
                    try {
                        temp.outputStream().buffered().use { BackupCodec.write(backup, it) }
                        requireNotNull(resolver.openOutputStream(uri, "wt")).use { out ->
                            temp.inputStream().use { it.copyTo(out) }
                        }
                    } finally { temp.delete() }
                }
                mutable.value = BackupUiState(message = BackupMessage.EXPORTED)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: BackupLimitException) { mutable.value = BackupUiState(message = BackupMessage.EXPORT_LIMIT) }
            catch (_: Exception) { mutable.value = BackupUiState(message = BackupMessage.EXPORT_FAILED) }
        }
    }

    fun inspect(uri: Uri) {
        if (mutable.value.busy) return
        mutable.value = BackupUiState(busy = true)
        viewModelScope.launch {
            try {
                // Only the versioned YT backup format can enter the restore confirmation.
                // Other supported data is imported as subscriptions without a second prompt.
                val backup = withContext(Dispatchers.IO) {
                    try { requireNotNull(resolver.openInputStream(uri)).use { BackupCodec.read(it) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { null }
                }
                if (backup != null) mutable.value = BackupUiState(preview = backup)
                else {
                    val result = withContext(Dispatchers.IO) {
                        TakeoutImporter.importFiles(getApplication<Application>(), listOf(uri)) { batch -> library.importTakeout(batch) }
                    }
                    mutable.value = BackupUiState(takeout = result)
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = BackupUiState(message = BackupMessage.INVALID_FILE) }
        }
    }

    fun confirm() {
        val backup = mutable.value.preview ?: return
        mutable.value = BackupUiState(busy = true)
        viewModelScope.launch {
            try {
                library.importLibrary(backup)
                mutable.value = BackupUiState(message = BackupMessage.IMPORTED)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = BackupUiState(message = BackupMessage.IMPORT_FAILED) }
        }
    }

    fun dismiss() { if (!mutable.value.busy) mutable.value = BackupUiState() }
}
