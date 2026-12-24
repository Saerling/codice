package android.util

open class LruCache<K : Any, V : Any>(private val maximo: Int) {
    private val mapa = LinkedHashMap<K, V>(16, 0.75f, true)
    private var ocupado = 0

    protected open fun sizeOf(key: K, value: V): Int = 1

    @Synchronized fun get(key: K): V? = mapa[key]

    @Synchronized fun put(key: K, value: V): V? {
        val antes = mapa.put(key, value)
        if (antes != null) ocupado -= sizeOf(key, antes)
        ocupado += sizeOf(key, value)
        val it = mapa.entries.iterator()
        while (ocupado > maximo && it.hasNext()) {
            val e = it.next()
            if (e.key == key) continue
            ocupado -= sizeOf(e.key, e.value)
            it.remove()
        }
        return antes
    }

    @Synchronized fun evictAll() { mapa.clear(); ocupado = 0 }
}
