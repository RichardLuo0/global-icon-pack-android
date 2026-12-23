package com.richardluo.globalIconPack.utils

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

open class ContextVM(app: Application) : AndroidViewModel(app) {
  protected val context: Context
    get() = getApplication()
}

interface ILoadable {
  val loading: Int

  suspend fun <T> runLoading(block: suspend () -> T): T

  fun launchLoading(scope: CoroutineScope, block: suspend () -> Unit)
}

class Loadable : ILoadable {
  override var loading by mutableIntStateOf(0)

  override suspend fun <T> runLoading(block: suspend () -> T): T {
    try {
      loading++
      return block()
    } finally {
      loading--
    }
  }

  override fun launchLoading(scope: CoroutineScope, block: suspend () -> Unit) {
    scope.launch { runLoading(block) }
  }
}
