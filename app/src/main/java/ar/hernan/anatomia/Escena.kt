package ar.hernan.anatomia

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val VERTICE = """#version 300 es
uniform mat4 uMvp;
uniform mat4 uModelo;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
out vec3 vNormal;
void main() {
    vNormal = mat3(uModelo) * aNormal;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

private const val FRAGMENTO = """#version 300 es
precision mediump float;
uniform vec3 uColor;
uniform vec3 uLuz;
uniform float uAmbiente;
uniform float uAlfa;
in vec3 vNormal;
out vec4 color;
void main() {
    vec3 n = normalize(vNormal);
    if (!gl_FrontFacing) n = -n;
    float d = max(dot(n, uLuz), 0.0);
    color = vec4(uColor * (uAmbiente + (1.0 - uAmbiente) * d), uAlfa);
}
"""

/** Estado de cámara y luz. Se modifica desde la interfaz y se lee al dibujar. */
class Escena(val piezas: List<Pieza>) : GLSurfaceView.Renderer {
    @Volatile var giro = 0f
    @Volatile var inclinacion = 0f
    @Volatile var distancia = 110f
    @Volatile var panX = 0f
    @Volatile var panY = 0f
    @Volatile var luzAzimut = -35f
    @Volatile var luzAltura = 35f
    @Volatile var grafito = false
    @Volatile var opacidadPiel = 1f
    @Volatile var seleccion: Pieza? = null

    private var programa = 0
    private var ancho = 1
    private var alto = 1
    private val campo = 22f               // campo visual angosto: poca deformación
    private val centroY = 154f

    private fun matrizModelo(): FloatArray {
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.rotateM(m, 0, inclinacion, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, giro, 0f, 1f, 0f)
        Matrix.translateM(m, 0, 0f, -centroY, 0f)
        return m
    }

    private fun matrizCompleta(modelo: FloatArray): FloatArray {
        val p = FloatArray(16)
        val v = FloatArray(16)
        val pv = FloatArray(16)
        val r = FloatArray(16)
        Matrix.perspectiveM(p, 0, campo, ancho.toFloat() / alto, 5f, 600f)
        Matrix.setIdentityM(v, 0)
        Matrix.translateM(v, 0, panX, panY, -distancia)
        Matrix.multiplyMM(pv, 0, p, 0, v, 0)
        Matrix.multiplyMM(r, 0, pv, 0, modelo, 0)
        return r
    }

    /** Centímetros del modelo que representa un píxel, a la distancia actual. */
    fun cmPorPixel() = 2f * distancia * tan(Math.toRadians(campo / 2.0)).toFloat() / alto

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        programa = GLES30.glCreateProgram()
        GLES30.glAttachShader(programa, compilar(GLES30.GL_VERTEX_SHADER, VERTICE))
        GLES30.glAttachShader(programa, compilar(GLES30.GL_FRAGMENT_SHADER, FRAGMENTO))
        GLES30.glLinkProgram(programa)
        for (pieza in piezas) {
            val ids = IntArray(2)
            GLES30.glGenBuffers(2, ids, 0)
            pieza.vbo = ids[0]
            pieza.ibo = ids[1]
            val vb = ByteBuffer.allocateDirect(pieza.vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            vb.put(pieza.vertices).position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pieza.vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, pieza.vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)
            val ib = ByteBuffer.allocateDirect(pieza.indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
            ib.put(pieza.indices).position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, pieza.ibo)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, pieza.indices.size * 4, ib, GLES30.GL_STATIC_DRAW)
        }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun compilar(tipo: Int, codigo: String): Int {
        val s = GLES30.glCreateShader(tipo)
        GLES30.glShaderSource(s, codigo)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
        return s
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        ancho = width
        alto = height
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClearColor(0.12f, 0.12f, 0.12f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(programa)
        val modelo = matrizModelo()
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(programa, "uModelo"), 1, false, modelo, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(programa, "uMvp"), 1, false, matrizCompleta(modelo), 0)
        val az = Math.toRadians(luzAzimut.toDouble())
        val al = Math.toRadians(luzAltura.toDouble())
        GLES30.glUniform3f(GLES30.glGetUniformLocation(programa, "uLuz"),
            (cos(al) * sin(az)).toFloat(), sin(al).toFloat(), (cos(al) * cos(az)).toFloat())
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programa, "uAmbiente"), if (grafito) 0.10f else 0.25f)
        val uColor = GLES30.glGetUniformLocation(programa, "uColor")
        val uAlfa = GLES30.glGetUniformLocation(programa, "uAlfa")
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glEnableVertexAttribArray(1)

        // Primero todo lo opaco.
        val alfa = opacidadPiel
        val translucida = alfa < 0.99f
        GLES30.glUniform1f(uAlfa, 1f)
        for (p in piezas) if (!p.oculta && !(translucida && p.capa == 2)) dibujar(p, uColor)

        if (translucida) {
            // Pasada de profundidad: deja visible una sola capa de piel, sin superposiciones.
            GLES30.glColorMask(false, false, false, false)
            for (p in piezas) if (!p.oculta && p.capa == 2) dibujar(p, uColor)
            GLES30.glColorMask(true, true, true, true)

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
            GLES30.glDepthFunc(GLES30.GL_LEQUAL)
            GLES30.glUniform1f(uAlfa, alfa)
            for (p in piezas) if (!p.oculta && p.capa == 2) dibujar(p, uColor)
            GLES30.glDepthFunc(GLES30.GL_LESS)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun dibujar(p: Pieza, uColor: Int) {
        val iris = p.nombre.startsWith("Iris")
        fun color(r: Float, g: Float, b: Float) = GLES30.glUniform3f(uColor, r, g, b)
        fun gris(v: Float) = color(v, v, v)
        when {
            p === seleccion -> color(0.25f, 0.65f, 0.95f)
            grafito -> gris(if (iris) 0.30f else if (p.capa == 3) 0.35f else 0.80f)
            p.capa == 0 -> color(0.90f, 0.85f, 0.73f)
            p.capa == 1 -> color(0.70f, 0.30f, 0.25f)
            p.capa == 2 -> color(0.84f, 0.66f, 0.56f)
            p.capa == 3 -> color(0.30f, 0.22f, 0.16f)
            iris -> color(0.28f, 0.18f, 0.12f)
            else -> color(0.93f, 0.91f, 0.88f)
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, p.vbo)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, p.ibo)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.indices.size, GLES30.GL_UNSIGNED_INT, 0)
    }

    /** Devuelve la pieza visible más cercana bajo el dedo. */
    fun tocar(x: Float, y: Float): Pieza? {
        val inv = FloatArray(16)
        if (!Matrix.invertM(inv, 0, matrizCompleta(matrizModelo()), 0)) return null
        val nx = 2f * x / ancho - 1f
        val ny = 1f - 2f * y / alto
        fun punto(z: Float): FloatArray {
            val r = FloatArray(4)
            Matrix.multiplyMV(r, 0, inv, 0, floatArrayOf(nx, ny, z, 1f), 0)
            return floatArrayOf(r[0] / r[3], r[1] / r[3], r[2] / r[3])
        }
        val o = punto(-1f)
        val f = punto(1f)
        val d = FloatArray(3) { f[it] - o[it] }
        var mejor = Float.MAX_VALUE
        var elegida: Pieza? = null
        for (p in piezas) {
            if (p.oculta || (p.capa == 2 && opacidadPiel < 0.5f) || !cruzaCaja(o, d, p)) continue
            val v = p.vertices
            val ix = p.indices
            var i = 0
            while (i < ix.size) {
                val a = ix[i] * 6
                val b = ix[i + 1] * 6
                val c = ix[i + 2] * 6
                i += 3
                val e1x = v[b] - v[a]; val e1y = v[b + 1] - v[a + 1]; val e1z = v[b + 2] - v[a + 2]
                val e2x = v[c] - v[a]; val e2y = v[c + 1] - v[a + 1]; val e2z = v[c + 2] - v[a + 2]
                val px = d[1] * e2z - d[2] * e2y
                val py = d[2] * e2x - d[0] * e2z
                val pz = d[0] * e2y - d[1] * e2x
                val det = e1x * px + e1y * py + e1z * pz
                if (det > -1e-7f && det < 1e-7f) continue
                val tx = o[0] - v[a]; val ty = o[1] - v[a + 1]; val tz = o[2] - v[a + 2]
                val u = (tx * px + ty * py + tz * pz) / det
                if (u < 0f || u > 1f) continue
                val qx = ty * e1z - tz * e1y
                val qy = tz * e1x - tx * e1z
                val qz = tx * e1y - ty * e1x
                val w = (d[0] * qx + d[1] * qy + d[2] * qz) / det
                if (w < 0f || u + w > 1f) continue
                val t = (e2x * qx + e2y * qy + e2z * qz) / det
                if (t > 0f && t < mejor) {
                    mejor = t
                    elegida = p
                }
            }
        }
        return elegida
    }

    private fun cruzaCaja(o: FloatArray, d: FloatArray, p: Pieza): Boolean {
        var entra = 0f
        var sale = Float.MAX_VALUE
        for (k in 0..2) {
            val t1 = (p.minimo[k] - o[k]) / d[k]
            val t2 = (p.maximo[k] - o[k]) / d[k]
            entra = maxOf(entra, minOf(t1, t2))
            sale = minOf(sale, maxOf(t1, t2))
        }
        return entra <= sale
    }
}
