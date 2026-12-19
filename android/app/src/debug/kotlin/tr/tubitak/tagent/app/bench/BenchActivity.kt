package tr.tubitak.tagent.app.bench

import android.app.Activity
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import tr.tubitak.tagent.app.TAgentApplication

/**
 * Yalnızca debug: `adb shell am start -n tr.tubitak.tagent/.bench.BenchActivity --es goal "…"` görevi başlatır.
 * Onayları temkinsiz bir test kullanıcısı gibi kabul eder; görev bitince logcat'e `TAgentBench` etiketiyle
 * tek satır JSON yazar (sonuç, süre, aşama süreleri).
 */
class BenchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val goal = intent.getStringExtra("goal").orEmpty()
        val container = (application as TAgentApplication).container
        if (intent.getBooleanExtra("stop", false)) container.agent.stop("bench")
        if (goal.isNotBlank()) {
            watch(container)
            container.agent.newTask()
            container.agent.start(goal)
        }
        finish()
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var job: Job? = null

        fun watch(container: tr.tubitak.tagent.app.AppContainer) {
            if (job != null) return
            job = scope.launch {
                var reported: Any? = null
                container.agent.state.collect { s ->
                    s.consent?.let { container.agent.consent(it.id, true) }
                    val r = s.result
                    if (r != null && s.state.isFinished && r !== reported) {
                        reported = r
                        val stages = JSONObject()
                        container.lastStageTimings.forEach { (k, v) -> stages.put(k, v) }
                        val line = JSONObject()
                            .put("state", s.state.name)
                            .put("verified", r.verified)
                            .put("duration_ms", r.durationMs)
                            .put("steps", s.steps.size)
                            .put("summary", r.summaryTr.take(200))
                            .put("stages", stages)
                        Log.i("TAgentBench", line.toString())
                    }
                }
            }
        }
    }
}
