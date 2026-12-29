package ar.hernan.anatomia

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Pieza(
    val capa: Int,              // 0 hueso, 1 músculo, 2 piel, 3 cabello, 4 ojos
    val nombre: String,
    val vertices: FloatArray,   // x,y,z,nx,ny,nz
    val indices: IntArray
) {
    var oculta = false
    val minimo = FloatArray(3) { Float.MAX_VALUE }
    val maximo = FloatArray(3) { -Float.MAX_VALUE }
    var vbo = 0
    var ibo = 0

    init {
        for (i in vertices.indices step 6) for (k in 0..2) {
            minimo[k] = minOf(minimo[k], vertices[i + k])
            maximo[k] = maxOf(maximo[k], vertices[i + k])
        }
    }
}

fun cargarModelo(entrada: InputStream): List<Pieza> {
    val b = ByteBuffer.wrap(entrada.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
    b.position(4)
    return List(b.int) {
        val capa = b.get().toInt()
        val bytes = ByteArray(b.short.toInt())
        b.get(bytes)
        val nv = b.int
        val nt = b.int
        val v = FloatArray(nv * 6)
        b.asFloatBuffer().get(v)
        b.position(b.position() + v.size * 4)
        val ix = IntArray(nt * 3)
        b.asIntBuffer().get(ix)
        b.position(b.position() + ix.size * 4)
        Pieza(capa, String(bytes, Charsets.UTF_8), v, ix)
    }
}
