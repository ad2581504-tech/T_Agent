package tr.tubitak.tagent.core.agent

import java.util.concurrent.atomic.AtomicReference

/**
 * Acil durdurma anahtarı. Overlay'deki Durdur düğmesi, bildirimdeki Durdur
 * eylemi ve uygulama içi düğme aynı nesneyi tetikler; ajan döngüsü her
 * adımdan önce ve sonra kontrol eder.
 */
class KillSwitch {
    private val source = AtomicReference<String?>(null)

    /** Tetikler. İlk tetikleyen kaynak kaydedilir; zaten tetikliyse `false`. */
    fun trigger(from: String): Boolean = source.compareAndSet(null, from)

    fun reset() = source.set(null)

    val isActive: Boolean get() = source.get() != null

    val triggeredBy: String? get() = source.get()
}
