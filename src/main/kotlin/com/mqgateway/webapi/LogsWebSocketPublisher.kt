package com.mqgateway.webapi

import ch.qos.logback.classic.spi.ILoggingEvent
import io.micronaut.websocket.WebSocketBroadcaster
import io.micronaut.websocket.WebSocketSession

/**
 * Keeps the last log entries for the web UI and broadcasts every new one to the connected clients.
 *
 * Log events come from whichever thread logs, while the last logs are sent from the thread serving a newly connected client,
 * so every access to [lastLogs] is synchronized on it. Messages are sent outside of that lock, because sending waits for network I/O.
 */
class LogsWebSocketPublisher(
  private val broadcaster: WebSocketBroadcaster,
) {
  private val lastLogs = ArrayDeque<GatewayLogsServerWebSocket.Log>(LAST_LOGS_SIZE)

  fun sendLastLogs(session: WebSocketSession) {
    session.sendSync(GatewayLogsServerWebSocket.InitialLogsMessage(lastLogsSnapshot()))
  }

  fun onLogEvent(event: ILoggingEvent) {
    val log = GatewayLogsServerWebSocket.Log(event.message, event.timeStamp, event.level.toString(), event.loggerName)
    keepInLastLogs(log)
    broadcaster.broadcastSync(
      GatewayLogsServerWebSocket.LogMessage(log),
    ) { it.attributes.getValue("type") == "logs" }
  }

  private fun keepInLastLogs(log: GatewayLogsServerWebSocket.Log) {
    synchronized(lastLogs) {
      if (lastLogs.size >= LAST_LOGS_SIZE) {
        lastLogs.removeFirst()
      }
      lastLogs.addLast(log)
    }
  }

  /**
   * Returns a copy, so it can be serialized while new log events keep changing [lastLogs].
   */
  private fun lastLogsSnapshot(): List<GatewayLogsServerWebSocket.Log> = synchronized(lastLogs) { lastLogs.toList() }

  companion object {
    private const val LAST_LOGS_SIZE = 1000
  }
}
