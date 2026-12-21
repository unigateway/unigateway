package com.mqgateway.webapi

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import org.slf4j.LoggerFactory

class WebSocketLogAppender(
  private val logsWebSocketPublisher: LogsWebSocketPublisher,
) : AppenderBase<ILoggingEvent>() {
  override fun append(eventObject: ILoggingEvent) {
    logsWebSocketPublisher.onLogEvent(eventObject)
  }

  fun attach() {
    this.context = LoggerFactory.getILoggerFactory() as LoggerContext
    this.start()
    mqGatewayLogger().addAppender(this)
  }

  fun close() {
    mqGatewayLogger().detachAppender(this)
    this.stop()
  }

  private fun mqGatewayLogger(): Logger = LoggerFactory.getLogger(MQGATEWAY_LOGGER_NAME) as Logger

  companion object {
    const val MQGATEWAY_LOGGER_NAME = "com.mqgateway"
  }
}
