package io.github.zzeehhqo59.yt

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.database.BackupCodec
import io.github.zzeehhqo59.yt.core.database.LibraryBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupMessage { EXPORTED, IMPORTED, EXPORT_FAILED, INVALID_FILE, IMPORT_FAILED }
data class BackupUiState(val busy: Boolean = false, val preview: LibraryBackup? = null, val message: BackupMessage? = null)

class BackupViewModel(application: Application) : AndroidViewModel(application) {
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
                    requireNotNull(resolver.openOutputStream(uri, "wt")).use { BackupCodec.write(backup, it) }
                }
                mutable.value = BackupUiState(message = BackupMessage.EXPORTED)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.value = BackupUiState(message = BackupMessage.EXPORT_FAILED) }
        }
    }

    fun inspect(uri: Uri) {
        if (mutable.value.busy) return
        mutable.value = BackupUiState(busy = true)
        viewModelScope.launch {
            try {
                val backup = withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openInputStream(uri)).use { BackupCodec.read(it) }
                }
                mutable.value = BackupUiState(preview = backup)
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
