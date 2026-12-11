package tr.tubitak.tagent.core.model

import kotlinx.serialization.json.Json

/** Model çıktısı ve kayıtlar için ortak JSON yapılandırması. */
val AgentJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}
