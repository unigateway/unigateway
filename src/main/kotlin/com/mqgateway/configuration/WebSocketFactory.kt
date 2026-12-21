package com.mqgateway.configuration

import com.mqgateway.webapi.GatewayDevicesStateHandler
import com.mqgateway.webapi.GatewayWebSocketUpdateListener
import com.mqgateway.webapi.LogsWebSocketPublisher
import com.mqgateway.webapi.WebSocketLogAppender
import io.micronaut.context.annotation.Bean
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Requires
import io.micronaut.websocket.WebSocketBroadcaster
import jakarta.inject.Singleton

@Factory
@Requires(property = "gateway.websocket.enabled", value = "true")
internal class WebSocketFactory {
  @Singleton
  fun logsWebSocketPublisher(broadcaster: WebSocketBroadcaster): LogsWebSocketPublisher = LogsWebSocketPublisher(broadcaster)

  /**
   * Created eagerly (@Context), so the appender is attached before StartupEvent is published.
   * Startup log lines are written by StartupEvent listeners, and those run in no guaranteed order.
   */
  @Context
  @Bean(preDestroy = "close")
  fun webSocketLogAppender(logsWebSocketPublisher: LogsWebSocketPublisher): WebSocketLogAppender =
    WebSocketLogAppender(logsWebSocketPublisher).also { it.attach() }

  @Singleton
  fun gatewayDevicesStateHandler(): GatewayDevicesStateHandler = GatewayDevicesStateHandler()

  @Singleton
  fun gatewayWebSocketUpdateListener(broadcaster: WebSocketBroadcaster): GatewayWebSocketUpdateListener = GatewayWebSocketUpdateListener(broadcaster)
}
