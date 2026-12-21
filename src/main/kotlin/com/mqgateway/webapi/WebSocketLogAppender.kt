package com.mqgateway.webapi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.LoggerContextListener
import ch.qos.logback.core.AppenderBase
import org.slf4j.LoggerFactory

/**
 * Logback appender passing MqGateway log events to the web UI.
 *
 * It is attached in code, not in the Logback configuration file, so a Logback reset would drop it.
 * Micronaut resets Logback when log levels are set with "logger.*" properties (on startup and on every refresh),
 * which is why the appender listens for resets and attaches itself again.
 */
class WebSocketLogAppender(
  private val logsWebSocketPublisher: LogsWebSocketPublisher,
) : AppenderBase<ILoggingEvent>(),
  LoggerContextListener {
  private val loggerContext = LoggerFactory.getILoggerFactory() as LoggerContext

  override fun append(eventObject: ILoggingEvent) {
    logsWebSocketPublisher.onLogEvent(eventObject)
  }

  fun attach() {
    this.context = loggerContext
    loggerContext.addListener(this)
    attachToLogger()
  }

  fun close() {
    loggerContext.removeListener(this)
    loggerContext.getLogger(MQGATEWAY_LOGGER_NAME).detachAppender(this)
    this.stop()
  }

  private fun attachToLogger() {
    this.start()
    loggerContext.getLogger(MQGATEWAY_LOGGER_NAME).addAppender(this)
  }

  override fun isResetResistant(): Boolean = true

  override fun onReset(context: LoggerContext) = attachToLogger()

  override fun onStart(context: LoggerContext) {}

  override fun onStop(context: LoggerContext) {}

  override fun onLevelChange(
    logger: Logger,
    level: Level?,
  ) {}

  companion object {
    const val MQGATEWAY_LOGGER_NAME = "com.mqgateway"
  }
}
