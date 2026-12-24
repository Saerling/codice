package android.database

import java.io.Closeable

interface Cursor : Closeable {
    fun moveToFirst(): Boolean
    fun getColumnIndex(nombre: String): Int
    fun getString(i: Int): String?
    fun getLong(i: Int): Long
}
