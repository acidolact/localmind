package dev.ustno.mind.assist

/** The two situations in which the panel probes the microphone, in this order. */
enum class MindProbeCase(val label: String) {
    PanelVisible("panel visible"),
    PanelHidden("panel hidden")
}

/** The case that follows [done]; null as [done] gives the first one, null as the result means the end. */
fun mindProbeNext(done: MindProbeCase?): MindProbeCase? = when (done) {
    null -> MindProbeCase.PanelVisible
    MindProbeCase.PanelVisible -> MindProbeCase.PanelHidden
    MindProbeCase.PanelHidden -> null
}

/** Report line when the microphone permission is missing: the panel never asks for it. */
fun mindProbeDeniedLine(): String =
    "mic: case=panel permission missing, open the app, grant the microphone, then long press the gear again"
