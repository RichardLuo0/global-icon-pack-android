package com.richardluo.globalIconPack.utils

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class ContextVM(app: Application) : AndroidViewModel(app) {
  protected val context: Context
    get() = getApplication()
}

interface ILoadable {
  val loading: Int

  suspend fun <T> runLoading(block: suspend () -> T)

  /** Run the block on [Dispatchers.IO]. */
  fun <T> launchLoading(scope: CoroutineScope, block: suspend () -> T)
}

class Loadable : ILoadable {
  override var loading by mutableIntStateOf(0)

  override suspend fun <T> runLoading(block: suspend () -> T) {
    try {
      loading++
      block()
    } finally {
      loading--
    }
  }

  override fun <T> launchLoading(scope: CoroutineScope, block: suspend () -> T) {
    scope.launch { runLoading { withContext(Dispatchers.IO) { block() } } }
  }
}
