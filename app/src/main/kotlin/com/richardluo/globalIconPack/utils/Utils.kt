package com.richardluo.globalIconPack.utils

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.graphics.drawable.Drawable.ConstantState
import android.os.Build
import android.util.Log
import android.util.Xml
import android.widget.Toast
import androidx.annotation.CheckResult
import androidx.collection.LruCache
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.richardluo.globalIconPack.BuildConfig
import com.richardluo.globalIconPack.MyApplication.Companion.context
import com.richardluo.globalIconPack.utils.Logger.TAG
import com.topjohnwu.superuser.Shell
import java.io.File
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combineTransform
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

@CheckResult
fun Int.withHighByte(flag: Int): Int {
  return this and 0x00ffffff or flag
}

fun Int.highByte(): Int {
  return this and 0xff000000.toInt()
}

fun Int.isHighByte(flag: Int): Boolean {
  return highByte() == flag
}

// Fix when classname is empty
fun unflattenFromString(str: String): ComponentName? {
  val sep = str.indexOf('/')
  if (sep < 0) {
    return null
  }
  val pkg = str.take(sep)
  var cls = str.substring(sep + 1)
  if (cls.isNotEmpty() && cls[0] == '.') {
    cls = pkg + cls
  }
  return ComponentName(pkg, cls)
}

infix fun String.rEqual(other: String): Boolean {
  if (length != other.length) return false
  for (i in other.indices) if (this[length - 1 - i] != other[length - 1 - i]) return false
  return true
}

infix fun String.rNEqual(other: String) = !rEqual(other)

fun <T> Array<T>.rGet(i: Int) = getOrNull(if (i >= 0) i else size + i)

fun <T> List<T>.rGet(i: Int) = getOrNull(if (i >= 0) i else size + i)

fun <T> Array<T>.rSet(i: Int, obj: T) {
  val index = if (i >= 0) i else size + i
  if (index in indices) this[index] = obj
}

inline fun <reified T> Any?.asType() = this as? T

inline fun Boolean.ifTrue(block: () -> Unit) = if (this) block() else this

inline fun Boolean.ifFalse(block: () -> Unit) = if (!this) block() else this

inline fun List<*>?.ifNullOrEmpty(block: () -> Unit) = if (isNullOrEmpty()) block() else this

inline fun <T> Result<T>.getOrNull(block: (Throwable) -> Unit) = getOrElse {
  block(it)
  null
}

inline fun <K, V> MutableMap<K, V?>.getOrPutNullable(key: K, defaultValue: () -> V?) =
  if (containsKey(key)) get(key) else defaultValue().also { put(key, it) }

val isInMod by lazy {
  val currentProcessName =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
    else {
      // Fallback for API < 28
      val pid = android.os.Process.myPid()
      val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
      manager.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName ?: ""
    }

  currentProcessName != BuildConfig.APPLICATION_ID
}

/** Whether the current thread is handling a binder call from another process. */
fun isInBinderCall() = android.os.Binder.getCallingPid() != android.os.Process.myPid()

fun String.ifNotEmpty(block: (String) -> String) = if (isNotEmpty()) block(this) else this

operator fun XmlPullParser.get(key: String): String? = this.getAttributeValue(null, key)

suspend fun <K : Any, V : Any> LruCache<K, V>.getOrPut(
  key: K,
  taskMap: MutableMap<K, Deferred<V>>,
  scope: CoroutineScope,
  load: suspend () -> V,
): V {
  val cache = this
  val task =
    synchronized(cache) {
      val value = cache[key]
      if (value != null) return value

      taskMap.getOrPut(key) {
        // The caller may be cancelled while waiting, so the task has to store the result and remove
        // itself. Start lazily so that it never finishes before being added to the taskMap.
        scope.async(start = CoroutineStart.LAZY) {
          try {
            load().also { synchronized(cache) { cache.put(key, it) } }
          } finally {
            synchronized(cache) { taskMap.remove(key) }
          }
        }
      }
    }
  return task.await()
}

@Composable fun <T> StateFlow<T>.getState() = collectAsStateWithLifecycle()

@Composable fun <T> StateFlow<T>.getValue() = collectAsStateWithLifecycle().value

@Composable fun <T> Flow<T>.getState(init: T) = collectAsStateWithLifecycle(init)

@Composable fun <T> Flow<T>.getValue(init: T) = collectAsStateWithLifecycle(init).value

@OptIn(FlowPreview::class)
fun Flow<CharSequence>.debounceInput(delay: Long = 300L) = debounce {
  if (it.isEmpty()) 0L else delay
}

fun flowTrigger() =
  MutableSharedFlow<Unit>(1, onBufferOverflow = BufferOverflow.DROP_OLDEST).apply { tryEmit(Unit) }

suspend fun MutableSharedFlow<Unit>.emit() = emit(Unit)

fun MutableSharedFlow<Unit>.tryEmit() = tryEmit(Unit)

inline fun <R> runSafe(crossinline block: () -> R) = run { block() }

inline fun <T, R> T.runSafe(crossinline block: T.() -> R) = run { block() }

suspend inline fun <R> runCatchingToast(
  context: Context,
  crossinline message: (Throwable) -> String = { it.toString() },
  onFailure: (Throwable) -> Unit = {},
  block: suspend () -> R,
) =
  try {
      Result.success(block())
    } catch (e: Throwable) {
      Result.failure(e)
    }
    .onFailure {
      Log.e(TAG, "", it)
      withContext(Dispatchers.Main) {
        Toast.makeText(context, message(it), Toast.LENGTH_LONG).show()
      }
      onFailure(it)
    }

inline fun <R> runCatchingToastOnMain(
  context: Context,
  crossinline message: (Throwable) -> String = { it.toString() },
  block: () -> R,
) =
  runCatching(block).onFailure {
    Log.e(TAG, "", it)
    Toast.makeText(context, message(it), Toast.LENGTH_LONG).show()
  }

inline fun <T, reified R> Array<T>.map(transform: (T) -> R): Array<R> {
  return Array(size) { i -> transform(this[i]) }
}

inline fun <T, reified R> Array<T>.mapIndexed(transform: (Int, T) -> R): Array<R> {
  return Array(size) { i -> transform(i, this[i]) }
}

inline fun <K, reified V> MutableMap<K, V>.getOrPut(
  keys: List<K>,
  fetch: (List<K>) -> Array<V>,
): List<V?> {
  val (hits, misses) = keys.indices.partition { contains(keys[it]) }
  val array = arrayOfNulls<V>(keys.size)
  hits.forEach { array[it] = this[keys[it]] }
  if (misses.isNotEmpty())
    fetch(misses.map { keys[it] }).forEachIndexed { i, value ->
      val index = misses[i]
      this[keys[index]] = value
      array[index] = value
    }
  return array.asList()
}

inline fun <T> Flow<List<T>?>.filter(
  searchText: Flow<CharSequence>,
  crossinline predicate: (T, CharSequence) -> Boolean,
) =
  combineTransform(searchText.debounceInput()) { items, text ->
      emit(null)
      items ?: return@combineTransform
      emit(if (text.isEmpty()) items else items.filter { predicate(it, text) })
    }
    .conflate()
    .flowOn(Dispatchers.Default)

fun Array<ConstantState?>.newDrawables() = map { it?.newDrawable() }

fun Array<ConstantState?>.getChangingConfigurations() =
  fold(0) { last, dr -> last or (dr?.changingConfigurations ?: 0) }

fun createCSS(vararg drawables: Drawable?): Array<ConstantState?>? = drawables.map {
  if (it == null) null else it.constantState ?: return@createCSS null
}

val Shell.Result.msg: String
  get() = "code: $code err: ${err.joinToString("\n")} out: ${out.joinToString("\n")}"

fun Shell.Result.throwOnFail(prefixMsg: String) {
  if (!isSuccess) throw Exception("$prefixMsg: $msg")
}

class ConsumablePadding(
  var start: Dp = 0.dp,
  var top: Dp = 0.dp,
  var end: Dp = 0.dp,
  var bottom: Dp = 0.dp,
) {
  fun consumeTop() = PaddingValues(top = top).also { top = 0.dp }

  fun consumeTopValue() = top.also { top = 0.dp }

  fun consumeBottom() = PaddingValues(bottom = bottom).also { bottom = 0.dp }

  fun consumeBottomValue() = bottom.also { bottom = 0.dp }

  fun consume() =
    PaddingValues(start, top, end, bottom).also {
      start = 0.dp
      top = 0.dp
      end = 0.dp
      bottom = 0.dp
    }
}

fun PaddingValues.consumable() =
  ConsumablePadding(
    start = calculateStartPadding(LayoutDirection.Ltr),
    top = calculateTopPadding(),
    end = calculateEndPadding(LayoutDirection.Ltr),
    bottom = calculateBottomPadding(),
  )

fun PaddingValues.newPadding(block: ConsumablePadding.() -> Unit) =
  consumable().apply(block).consume()

fun <Original, Saveable : Any> Saver<Original, Saveable>.nullable() =
  Saver<Original?, Saveable>(save = { it?.let { this.save(it) } }, restore = { this.restore(it) })

fun <T, K, V> mapSaver(
  save: SaverScope.(value: T) -> Map<K, V>,
  restore: (Map<K, V>) -> T?,
): Saver<T, out Any> =
  @Suppress("UNCHECKED_CAST")
  listSaver(
    save = {
      mutableListOf<Any?>().apply {
        save(it).forEach { entry ->
          add(entry.key)
          add(entry.value)
        }
      }
    },
    restore = { list ->
      val map = mutableMapOf<K, V>()
      check(list.size.rem(2) == 0) { "non-zero remainder" }
      var index = 0
      while (index < list.size) {
        val key = list[index] as K
        val value = list[index + 1] as V
        map[key] = value
        index += 2
      }
      restore(map)
    },
  )

fun <K, V, M : Map<K, V>> mapSaver(toOriginal: (Map<K, V>) -> M) =
  mapSaver(save = { it }, restore = { toOriginal(it) })

fun <K, V> Map<K, V>.toMutableStateMap() = SnapshotStateMap<K, V>().also { it.putAll(this.toMap()) }

@SuppressLint("DiscouragedApi")
fun parseXML(res: Resources, name: String, pack: String) = runCatching {
  res.getIdentifier(name, "xml", pack).takeIf { 0 != it }?.let { res.getXml(it) }
    ?: XmlPullParserFactory.newInstance().newPullParser().apply {
      setInput(res.assets.open("$name.xml"), Xml.Encoding.UTF_8.toString())
    }
}
  .getOrNull { Log.e(TAG, "", it) }

class RetryLazy<T : Any>(private val initializer: () -> T?) : ReadOnlyProperty<Any?, T?> {
  @Volatile private var value: T? = null

  override fun getValue(thisRef: Any?, property: KProperty<*>): T? {
    value?.let {
      return it
    }
    return synchronized(this) {
      value ?: initializer()?.also { value = it }
    }
  }
}

fun <T : Any> retryLazy(initializer: () -> T?) = RetryLazy(initializer)

class ResettableLazy<T>(private val block: () -> T) : ReadOnlyProperty<Any?, T> {

  @Volatile private var cached: Any? = UNSET

  @Suppress("UNCHECKED_CAST")
  fun get(): T {
    val c = cached
    if (c !== UNSET) return c as T
    return synchronized(this) {
      val c2 = cached
      if (c2 !== UNSET) c2 as T else block().also { cached = it }
    }
  }

  fun reset() {
    cached = UNSET
  }

  override fun getValue(thisRef: Any?, property: KProperty<*>): T = get()

  private object UNSET
}

fun <T> resettableLazy(block: () -> T) = ResettableLazy(block)

fun isAppGrantedRoot() =
  System.getenv("PATH")?.split(File.pathSeparator)?.any { dir ->
    dir.isNotEmpty() && File(dir, "su").canExecute()
  } ?: false
