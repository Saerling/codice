package com.saerling.codice

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.saerling.codice.ia.EstadoMotor
import com.saerling.codice.ia.MotorLocal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** El motor de la app abre un modelo de verdad y responde. Solo corre desde musa-android.yml. */
@RunWith(AndroidJUnit4::class)
class MusaEnAndroidTest {
    @Test fun abreYResponde() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val f = File("/data/local/tmp/modelo.litertlm")
        Log.i("MUSA", "modelo ${f.length()} se lee=${f.canRead()}; guardado de antes: ${ctx.cacheDir.list()?.toList()}")
        val m = MotorLocal(ctx)
        val t = System.currentTimeMillis()
        m.cargar(f, gpu = false, maxTokens = 1024)
        Log.i("MUSA", "estado ${m.estado.value} en ${System.currentTimeMillis() - t} ms")
        assertTrue("${m.estado.value}", m.estado.value is EstadoMotor.Listo)
        val r = m.generar("Respondes en español, en una frase corta.", "¿A qué temperatura funde el hierro?", 0.2, null)
        Log.i("MUSA", "responde: $r (${System.currentTimeMillis() - t} ms)")
        assertTrue(r, "15" in r)
        m.liberar()
    }
}
