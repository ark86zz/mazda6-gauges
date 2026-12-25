package pl.mazdagauges

import android.content.Intent
import android.graphics.Rect
import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class GaugeCarService : CarAppService() {
    // Do użytku prywatnego; wersja sklepowa wymagałaby listy zaufanych hostów.
    override fun createHostValidator() = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession() = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = GaugeScreen(carContext)
    }
}

/** Kategoria "nawigacja" jest używana, bo tylko ona pozwala rysować po ekranie auta. */
class GaugeScreen(ctx: CarContext) : Screen(ctx), SurfaceCallback, DefaultLifecycleObserver {
    private var surface: SurfaceContainer? = null
    private var area: Rect? = null
    private val renderer = GaugeRenderer()
    private var last = CarData()
    private val source = ObdSource(ctx) { data -> last = data; draw() }

    init { lifecycle.addObserver(this) }

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    }
    override fun onStart(owner: LifecycleOwner) = source.start()
    override fun onStop(owner: LifecycleOwner) = source.stop()

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) = synchronized(this) {
        surface = surfaceContainer
        draw()
    }
    override fun onVisibleAreaChanged(visibleArea: Rect) = synchronized(this) {
        area = visibleArea
        draw()
    }
    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) = synchronized(this) {
        surface = null
    }

    @Synchronized
    private fun draw() {
        val s = surface?.surface ?: return
        if (!s.isValid) return
        val canvas = s.lockCanvas(null) ?: return
        try {
            val full = Rect(0, 0, canvas.width, canvas.height)
            renderer.draw(canvas, area?.takeIf { !it.isEmpty } ?: full, last)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    override fun onGetTemplate(): Template = NavigationTemplate.Builder()
        .setActionStrip(
            ActionStrip.Builder()
                .addAction(Action.Builder().setTitle("Reset max").setOnClickListener {
                    renderer.reset(); draw()
                }.build())
                .build()
        )
        .build()
}
