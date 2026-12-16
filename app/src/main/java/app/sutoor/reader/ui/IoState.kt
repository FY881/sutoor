package app.sutoor.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A database/file read for composition that never runs on the main thread (v1.1 library smoothness).
 * The previous value is kept while a new read runs (produceState's holder is not keyed), so a key change never flashes
 * the [initial] value back. A failed read keeps the last good value.
 */
@Composable
fun <T> rememberIo(initial: T, vararg keys: Any?, read: suspend () -> T): State<T> =
    produceState(initial, *keys) {
        runCatching { withContext(Dispatchers.IO) { read() } }.onSuccess { value = it }
    }
