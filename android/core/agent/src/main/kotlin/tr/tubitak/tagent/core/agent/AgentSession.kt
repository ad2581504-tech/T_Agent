package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.flow.Flow
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.ConsentDecision

/**
 * Arayüzün ajanla konuştuğu tek yüz. UDF gereği arayüz yalnızca olay gönderir
 * ([start], [stop], [resolveConsent]) ve [events] akışını dinler; servise veya
 * ağa doğrudan dokunmaz.
 */
interface AgentSession {
    /** Görev boyunca yayılan olaylar; [AgentEvent.Finished] ile biter. */
    fun start(goal: String): Flow<AgentEvent>

    /** Acil durdurma. Hangi kaynaktan geldiği denetim kaydına yazılır. */
    fun stop(source: String)

    /** Bekleyen onay isteğini yanıtlar; bilinmeyen kimlikte `false`. */
    fun resolveConsent(id: String, decision: ConsentDecision): Boolean
}
