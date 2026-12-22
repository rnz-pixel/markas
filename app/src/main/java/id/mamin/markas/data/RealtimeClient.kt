package id.mamin.markas.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/**
 * Supabase Realtime (Phoenix protocol) subscription for new chat messages
 * in one room. Emits each inserted message as it arrives; the caller keeps
 * a slow polling fallback, so a dropped socket never loses messages.
 *
 * Author names are not part of the change record, so [authorNameFor]
 * resolves them from the already-loaded member list.
 */
class RealtimeClient(
    private val baseUrl: String,
    private val publishableKey: String
) {
    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    fun roomMessages(
        roomId: String,
        accessToken: String,
        authorNameFor: (String) -> String
    ): Flow<ChatMessage> = callbackFlow {
        val wsBase = baseUrl.trim().trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val url = "$wsBase/realtime/v1/websocket?apikey=$publishableKey&vsn=1.0.0"
        val topic = "realtime:room-$roomId"
        var ref = 0

        fun frame(event: String, payload: JSONObject, frameTopic: String = topic): String =
            JSONObject()
                .put("topic", frameTopic)
                .put("event", event)
                .put("payload", payload)
                .put("ref", (++ref).toString())
                .toString()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val joinPayload = JSONObject()
                    .put(
                        "config",
                        JSONObject()
                            .put(
                                "postgres_changes",
                                JSONArray().put(
                                    JSONObject()
                                        .put("event", "INSERT")
                                        .put("schema", "public")
                                        .put("table", "messages")
                                        .put("filter", "room_id=eq.$roomId")
                                )
                            )
                            .put(
                                "broadcast",
                                JSONObject().put("self", false)
                            )
                            .put(
                                "presence",
                                JSONObject().put("key", "")
                            )
                    )
                    .put("access_token", accessToken)
                webSocket.send(frame("phx_join", joinPayload))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val message = try {
                    JSONObject(text)
                } catch (e: Exception) {
                    return
                }
                if (message.optString("event") != "postgres_changes") return
                val record = message.optJSONObject("payload")
                    ?.optJSONObject("data")
                    ?.optJSONObject("record")
                    ?: return
                val id = record.optString("id")
                if (id.isBlank()) return
                val authorId = record.optString("author_id")
                trySend(
                    ChatMessage(
                        id = id,
                        roomId = record.optString("room_id").ifBlank { roomId },
                        authorId = authorId,
                        authorName = authorNameFor(authorId),
                        body = record.optString("body"),
                        createdAt = record.optString("created_at")
                    )
                )
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Polling fallback in the UI covers reconnect gaps; closing
                // the flow lets the collector restart the subscription.
                close(t)
            }
        }

        val socket = http.newWebSocket(
            Request.Builder().url(url).build(),
            listener
        )

        val heartbeat = launch {
            while (isActive) {
                delay(HEARTBEAT_MS)
                socket.send(frame("heartbeat", JSONObject(), frameTopic = "phoenix"))
            }
        }

        awaitClose {
            heartbeat.cancel()
            socket.send(frame("phx_leave", JSONObject()))
            socket.close(1000, null)
        }
    }

    private companion object {
        const val HEARTBEAT_MS = 25_000L
    }
}
