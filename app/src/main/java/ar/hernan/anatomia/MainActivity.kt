package ar.hernan.anatomia

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

class MainActivity : Activity() {
    private lateinit var escena: Escena
    private lateinit var visor: Visor
    private lateinit var titulo: TextView
    private var huesos = true
    private var musculos = true
    private var platisma = false
    private var piel = false
    private var pelo = true
    private var ojos = true
    private lateinit var panelOpacidad: LinearLayout
    private var aislada: Pieza? = null
    private val ocultas = HashSet<Pieza>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        escena = Escena(cargarModelo(assets.open("cabeza.bin")))
        visor = Visor(this)

        titulo = TextView(this)
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 17f
        titulo.gravity = Gravity.CENTER
        titulo.setPadding(16, 16, 16, 16)

        val capas = fila()
        boton(capas, "Piel") {
            piel = !piel
            it.text = marca("Piel", piel)
            panelOpacidad.visibility = if (piel) View.VISIBLE else View.GONE
            actualizar()
        }
        boton(capas, "Cabello ✓") { pelo = !pelo; it.text = marca("Cabello", pelo); actualizar() }
        boton(capas, "Ojos ✓") { ojos = !ojos; it.text = marca("Ojos", ojos); actualizar() }
        boton(capas, "Huesos ✓") { huesos = !huesos; it.text = marca("Huesos", huesos); actualizar() }
        boton(capas, "Músculos ✓") { musculos = !musculos; it.text = marca("Músculos", musculos); actualizar() }
        boton(capas, "Platisma") { platisma = !platisma; it.text = marca("Platisma", platisma); actualizar() }
        boton(capas, "Grafito") { escena.grafito = !escena.grafito; it.text = marca("Grafito", escena.grafito); visor.requestRender() }
        boton(capas, "Mover luz") { visor.moverLuz = !visor.moverLuz; it.text = marca("Mover luz", visor.moverLuz) }

        val acciones = fila()
        boton(acciones, "Aislar") { escena.seleccion?.let { p -> aislada = p; actualizar() } }
        boton(acciones, "Ocultar") {
            escena.seleccion?.let { p ->
                ocultas.add(p)
                aislada = null
                elegir(null)
                actualizar()
            }
        }
        boton(acciones, "Mostrar todo") { ocultas.clear(); aislada = null; actualizar() }
        boton(acciones, "Frente") { vista(0f) }
        boton(acciones, "3/4") { vista(-45f) }
        boton(acciones, "Perfil") { vista(-90f) }
        boton(acciones, "Créditos") { creditos() }

        val barra = LinearLayout(this)
        barra.orientation = LinearLayout.VERTICAL
        panelOpacidad = crearPanelOpacidad()
        barra.addView(panelOpacidad)
        barra.addView(desplazable(capas))
        barra.addView(desplazable(acciones))

        val raiz = FrameLayout(this)
        raiz.addView(visor)
        raiz.addView(titulo, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        raiz.addView(barra, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        raiz.fitsSystemWindows = true
        setContentView(raiz)
        elegir(null)
        actualizar()
    }

    override fun onPause() { super.onPause(); visor.onPause() }
    override fun onResume() { super.onResume(); visor.onResume() }

    private fun crearPanelOpacidad(): LinearLayout {
        val etiqueta = TextView(this)
        etiqueta.text = "Opacidad de piel: 100 %"
        etiqueta.setTextColor(Color.WHITE)
        etiqueta.gravity = Gravity.CENTER
        val control = SeekBar(this)
        control.max = 90
        control.progress = 90
        control.setPadding(48, 16, 48, 16)
        control.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, valor: Int, delUsuario: Boolean) {
                escena.opacidadPiel = (valor + 10) / 100f
                etiqueta.text = "Opacidad de piel: ${valor + 10} %"
                visor.requestRender()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.addView(etiqueta)
        panel.addView(control)
        panel.visibility = View.GONE
        return panel
    }

    private fun marca(texto: String, activo: Boolean) = if (activo) "$texto ✓" else texto

    private fun fila() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

    private fun desplazable(v: View) = HorizontalScrollView(this).apply { addView(v) }

    private fun boton(donde: LinearLayout, texto: String, accion: (Button) -> Unit) {
        val b = Button(this)
        b.text = texto
        b.isAllCaps = false
        b.setOnClickListener { accion(b) }
        donde.addView(b)
    }

    private fun vista(angulo: Float) {
        escena.giro = angulo
        escena.inclinacion = 0f
        escena.panX = 0f
        escena.panY = 0f
        escena.distancia = 110f
        visor.requestRender()
    }

    private fun elegir(p: Pieza?) {
        escena.seleccion = p
        titulo.text = p?.nombre ?: "Tocá una pieza para ver su nombre"
        visor.requestRender()
    }

    private fun actualizar() {
        val sola = aislada
        for (p in escena.piezas) {
            p.oculta = if (sola != null) p !== sola else {
                p in ocultas || (p.capa == 0 && !huesos) || (p.capa == 1 && !musculos) ||
                    (p.nombre.startsWith("Platisma") && !platisma) ||
                    (p.capa == 2 && !piel) || (p.capa == 3 && !(piel && pelo)) || (p.capa == 4 && !ojos)
            }
        }
        if (escena.seleccion?.oculta == true) elegir(null)
        visor.requestRender()
    }

    private fun creditos() {
        AlertDialog.Builder(this)
            .setTitle("Créditos")
            .setMessage("Modelos 3D: Z-Anatomy, basado en BodyParts3D (© The Database Center for Life Science).\n\n" +
                "Licencia CC BY-SA 4.0: creativecommons.org/licenses/by-sa/4.0/\n\n" +
                "Cambios: recorte de cabeza y cuello, conversión de formato, suavizado de la piel y nombres en español.")
            .setPositiveButton("Cerrar", null)
            .show()
    }

    /** Un dedo gira (o mueve la luz); dos dedos acercan y desplazan; un toque selecciona. */
    private inner class Visor(c: Context) : GLSurfaceView(c) {
        var moverLuz = false
        private var x0 = 0f
        private var y0 = 0f
        private var ux = 0f
        private var uy = 0f
        private var separacion = 0f
        private var arrastro = false

        init {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 24, 0)
            setRenderer(escena)
            renderMode = RENDERMODE_WHEN_DIRTY
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val dos = e.pointerCount >= 2
            val cx = if (dos) (e.getX(0) + e.getX(1)) / 2 else e.x
            val cy = if (dos) (e.getY(0) + e.getY(1)) / 2 else e.y
            val s = if (dos) hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) else 0f
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = cx; y0 = cy; ux = cx; uy = cy
                    arrastro = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    ux = cx; uy = cy; separacion = s
                    arrastro = true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    val queda = if (e.actionIndex == 0) 1 else 0
                    ux = e.getX(queda); uy = e.getY(queda)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(cx - x0) > 16 || abs(cy - y0) > 16) arrastro = true
                    if (!arrastro) return true
                    val dx = cx - ux
                    val dy = cy - uy
                    if (dos) {
                        if (s > 10f && separacion > 10f) {
                            escena.distancia = (escena.distancia * separacion / s).coerceIn(25f, 250f)
                        }
                        separacion = s
                        escena.panX += dx * escena.cmPorPixel()
                        escena.panY -= dy * escena.cmPorPixel()
                    } else if (moverLuz) {
                        escena.luzAzimut = (escena.luzAzimut + dx * 0.3f) % 360f
                        escena.luzAltura = (escena.luzAltura - dy * 0.3f).coerceIn(-85f, 85f)
                    } else {
                        escena.giro = (escena.giro + dx * 0.4f) % 360f
                        escena.inclinacion = (escena.inclinacion + dy * 0.4f).coerceIn(-90f, 90f)
                    }
                    ux = cx; uy = cy
                    requestRender()
                }
                MotionEvent.ACTION_UP -> if (!arrastro) elegir(escena.tocar(e.x, e.y))
            }
            return true
        }
    }
}
